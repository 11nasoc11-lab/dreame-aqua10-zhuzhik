"""One new line after a completed cleaning. Never override an unrelated pack."""
import asyncio,hashlib,ipaddress,logging,secrets,socket
from pathlib import Path
from aiohttp import web
from homeassistant.core import callback
from homeassistant.const import EVENT_HOMEASSISTANT_STARTED
from homeassistant.helpers.event import async_track_state_change_event, async_track_time_interval
from datetime import timedelta
from homeassistant.helpers.storage import Store
LOG=logging.getLogger(__name__)
V='vacuum.zhuzhik'
T='sensor.zhuzhik_task_status'
COUNT='sensor.zhuzhik_cleaning_count'
ROOT=Path(__file__).parent
IDS=('JZ63','JZ64','JZ65')
from .engine import choose, assemble, allowed, delay
from homeassistant.util import dt
import json, re
def local_ip():
    with socket.socket(socket.AF_INET,socket.SOCK_DGRAM) as s:
        s.connect(('192.168.1.1',9))
        ip=s.getsockname()[0]
        if ipaddress.ip_address(ip) not in ipaddress.ip_network('192.168.1.0/24'):
            raise RuntimeError('Home LAN not reachable')
        return ip
async def async_setup(hass, config):
    settings = config.get('zhuzhik_rotation') or {}
    if settings.get('enabled') is not True:
        return True
    prefix = settings.get('entity_prefix', 'zhuzhik')
    if not isinstance(prefix, str) or not re.fullmatch('[a-z0-9_]+', prefix):
        return False
    def name(entity):
        return entity.replace('.zhuzhik', '.' + prefix, 1)
    voice = name(V)
    def model_ok():
        robot = hass.states.get(voice)
        return bool(robot and robot.attributes.get('model', 'dreame.vacuum.r9547h') == 'dreame.vacuum.r9547h')
    release=json.loads(await hass.async_add_executor_job((ROOT/'approved.json').read_text))
    pools=release['pools']
    if not pools or not set(pools)<=set(map(str,[7,12,40,41,106,107,110,45,246,*range(492,508)])):
        return False
    locator=release.get('verified_locate')
    if set(pools)&{'45','246'} and (locator not in ('45','246') or set(pools)&{'45','246'}!={locator}):
        return False
    store=Store(hass,1,'zhuzhik_rotation_public_' + prefix)
    saved=await store.async_load() or release['initial']
    if saved.get('pack') not in IDS or set(saved.get('picks',{}))!=set(pools):return False
    if locator!='45' or len(pools)!=24 or sum(map(len,pools.values()))!=107:return False
    LOG.info('Жужик • 107 реплик, 24 группы, ожидаемый пакет %s', saved['pack'])
    generation=0
    async def grumble(token,wait):
        await asyncio.sleep(wait)
        if token!=generation or not armed or busy or saved.get('used'):return
        if pack()!=saved['pack'] or state('sensor.zhuzhik_charging_status')!='not_charging' or not allowed(state,dt.now().hour):return
        saved['used']=True
        await store.async_save(saved)
        if token!=generation or pack()!=saved['pack'] or not allowed(state,dt.now().hour):return
        try:
            await asyncio.wait_for(hass.services.async_call('vacuum','locate',{'entity_id':voice},blocking=True),timeout=10)
        except Exception as exc:
            LOG.warning('Locate skipped: %s',type(exc).__name__)
    armed=False
    attempted=-1
    busy=False
    def state(entity):
        s=hass.states.get(name(entity))
        return s.state if s else None
    def pack():
        s=hass.states.get(voice)
        return s.attributes.get('voice_packet_id') if s and model_ok() else None
    def ready():
        return (state(V)=='docked' and state(T)=='completed' and
            state('sensor.zhuzhik_error')=='no_error' and
            state('sensor.zhuzhik_status') in ('idle','charging','sleeping','charging_completed','fully_charged') and
            state('sensor.zhuzhik_charging_status') in ('charging','charging_completed') and
            state('sensor.zhuzhik_self_wash_base_status')=='idle' and
            state('sensor.zhuzhik_auto_empty_status')=='idle' and
            state('sensor.zhuzhik_battery_level') and state('sensor.zhuzhik_battery_level').isdigit() and
            int(state('sensor.zhuzhik_battery_level'))>=20 and pack()==saved['pack'])
    def counter():
        value=state(COUNT)
        return int(value) if value and value.isdigit() else -1
    def eligible(n):
        return n>max(attempted,saved.get('counter',release['initial']['counter'])) and ready() and not armed
    async def rotate(n):
        nonlocal busy,attempted
        if busy or not eligible(n):return
        busy=True
        runner=None
        try:
            # Let the station finish emptying and settle before writing a voice pack.
            await asyncio.sleep(40)
            if not eligible(n) or counter()!=n:return
            picks=choose(pools,saved['picks'])
            new='JZ65' if saved['pack']=='JZ64' else 'JZ64'
            blob=await hass.async_add_executor_job(assemble,picks)
            ip=await hass.async_add_executor_job(local_ip)
            route='/'+secrets.token_urlsafe(24)+'/voice.tar.gz'
            async def serve(request):
                if not request.remote or ipaddress.ip_address(request.remote) not in ipaddress.ip_network('192.168.1.0/24'):
                    raise web.HTTPNotFound()
                return web.Response(body=blob,content_type='application/gzip')
            app=web.Application()
            app.router.add_get(route,serve)
            runner=web.AppRunner(app,access_log=None,shutdown_timeout=2)
            await runner.setup()
            site=web.TCPSite(runner,ip,0)
            await site.start()
            if not eligible(n) or counter()!=n:return
            attempted=n
            args={'entity_id':voice,'lang_id':new,'md5':hashlib.md5(blob).hexdigest(),
                  'size':len(blob),'url':f'http://{ip}:{runner.addresses[0][1]}{route}'}
            await asyncio.wait_for(hass.services.async_call('dreame_vacuum','vacuum_install_voice_pack',args,blocking=True),timeout=30)
            for _ in range(30):
                await asyncio.sleep(2)
                if pack()==new:
                    saved.update(pack=new,picks=picks,used=False,counter=n)
                    await store.async_save(saved)
                    LOG.info('Confirmed voice %s',new)
                    return
            LOG.warning('Voice rotation not confirmed, leaving last known state unchanged')
        except Exception as exc:
            LOG.warning('Voice rotation stopped: %s',type(exc).__name__)
        finally:
            if runner:await runner.cleanup()
            busy=False
    @callback
    def reconcile(_=None):
        nonlocal armed
        if state(V)=='docked' and state(T)=='completed':
            armed=False
        n=counter()
        if not busy and eligible(n):
            hass.async_create_background_task(rotate(n),'Zhuzhik voice')
    @callback
    def changed(event):
        nonlocal armed,generation
        old=event.data.get('old_state')
        current=event.data.get('new_state')
        if not current or (old and current.state==old.state):return
        if current.entity_id==voice and current.state!='cleaning':
            generation+=1
        if current.entity_id==voice and current.state=='cleaning' and pack()==saved['pack']:
            if settings.get('grumble') is True and not armed and old and old.state in ('docked','idle') and locator in pools and not saved.get('used'):
                wait=delay()
                if wait is not None:hass.async_create_background_task(grumble(generation,wait),'Zhuzhik grumble')
            armed=True
        reconcile()
    async_track_state_change_event(hass,[voice,name(T),name(COUNT)],changed)
    async_track_time_interval(hass,reconcile,timedelta(minutes=1))
    @callback
    def report(event):
        LOG.info('Жужик • контроллер активен, пакет %s, состояние %s, уборок %s, обработано %s',pack(),state(V),counter(),saved.get('counter'))
        reconcile()
    hass.bus.async_listen_once(EVENT_HOMEASSISTANT_STARTED,report)
    return True
