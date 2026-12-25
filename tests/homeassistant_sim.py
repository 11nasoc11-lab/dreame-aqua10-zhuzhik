import sys,json,asyncio
from pathlib import Path
from unittest.mock import AsyncMock
from types import SimpleNamespace as NS
sys.path.insert(0,str(Path(sys.argv[1] if len(sys.argv)>1 else 'dist').resolve()/'custom_components'))
import zhuzhik_rotation as z
async def trial(scenario):
    calls=AsyncMock()
    tasks=[];events=[];periodic=[];startup=[]
    fake={z.V:'docked',z.COUNT:'45',z.T:'completed','sensor.zhuzhik_status':'idle','sensor.zhuzhik_error':'no_error','switch.zhuzhik_dnd':'off','sensor.zhuzhik_self_wash_base_status':'idle','sensor.zhuzhik_auto_empty_status':'idle','sensor.zhuzhik_stream_status':'idle','sensor.zhuzhik_charging_status':'charging_completed','sensor.zhuzhik_battery_level':'79'}
    disk=json.loads((z.ROOT/'approved.json').read_text())
    saved=disk['initial']
    saved['counter']=45
    store=NS(async_load=AsyncMock(return_value=saved),async_save=AsyncMock())
    z.Store=lambda *a:store
    z.async_track_state_change_event=lambda h,ids,f:events.append(f)
    z.async_track_time_interval=lambda h,f,t:periodic.append(f)
    z.dt=NS(now=lambda:NS(hour=14 if scenario!='night' else 22))
    z.delay=lambda:0
    z.asyncio=NS(sleep=AsyncMock(),wait_for=asyncio.wait_for)
    z.local_ip=lambda:'192.0.2.10'
    z.web=NS(Application=lambda:NS(router=NS(add_get=lambda *args:None)),AppRunner=lambda *args,**kwargs:NS(setup=AsyncMock(),cleanup=AsyncMock(),addresses=[('192.0.2.10',11223)]),TCPSite=lambda *args,**kwargs:NS(start=AsyncMock()))
    pack='JZ63'
    prefix='aqua10' if scenario=='prefix' else 'zhuzhik'
    def get(k):
        key=k.replace('.'+prefix,'.zhuzhik',1)
        if prefix!='zhuzhik' and key==k: return None
        return NS(state=fake.get(key),attributes={'voice_packet_id':pack})
    async def executor(fn,*args):
        return fn(*args)
    h=NS(states=NS(get=get),async_add_executor_job=executor,services=NS(async_call=calls),async_create_background_task=lambda t,n:tasks.append(t),bus=NS(async_listen_once=lambda a,f:startup.append(f)))
    assert await z.async_setup(h,{}) and not events
    assert await z.async_setup(h,{'zhuzhik_rotation':{'enabled':True,'grumble':scenario!='off','entity_prefix':prefix}})
    def change(to):
        old=get(z.V);fake[z.V]=to
        events[0](NS(data={'old_state':old,'new_state':NS(entity_id=z.V,state=to)}))
    if scenario in ('restart','prefix'):fake[z.COUNT]='48'
    startup[0](None)
    if scenario not in ('restart','prefix'):assert not tasks
    if scenario=='sleep':
        fake[z.COUNT]='47';periodic[0]()
    elif scenario in ('restart','prefix'):pass
    else:
        fake.update({z.T:'room_cleaning','sensor.zhuzhik_status':'room_cleaning','sensor.zhuzhik_charging_status':'not_charging'})
        change('cleaning')
        if scenario=='off':
            assert not tasks and not calls.await_count
            return
        assert len(tasks)==1
        if scenario=='pause':change('paused');change('cleaning')
        if scenario=='dnd':fake['switch.zhuzhik_dnd']='on'
        if scenario=='error':fake['sensor.zhuzhik_error']='error'
        if scenario=='wash':fake['sensor.zhuzhik_self_wash_base_status']='washing'
        if scenario=='other':pack='RU'
        await tasks.pop()
        assert calls.await_count==int(scenario in ('normal','new_task','same_count')),scenario
        if scenario=='normal':
            calls.assert_awaited_once_with('vacuum','locate',{'entity_id':z.V},blocking=True)
            change('paused');change('cleaning');assert not tasks
        fake[z.T]='completed';fake['sensor.zhuzhik_status']='idle';fake['sensor.zhuzhik_charging_status']='charging_completed'
        if scenario!='same_count':fake[z.COUNT]='46'
        change('docked')
    calls.reset_mock()
    async def service(domain,name,args,blocking):
        nonlocal pack
        assert args['entity_id']=='vacuum.'+prefix
        assert domain=='dreame_vacuum' and name=='vacuum_install_voice_pack' and args['lang_id']=='JZ64'
        assert 10000000<args['size']<12500000
        pack='JZ64'
    calls.side_effect=service
    if scenario=='new_task':fake[z.V]='cleaning'
    while tasks:await tasks.pop()
    assert calls.await_count==int(scenario not in ('error','wash','other','new_task','same_count')),scenario
    if calls.await_count:assert saved['pack']=='JZ64' and saved['used']==False and int(fake[z.COUNT])==saved['counter']
    periodic[0]();assert not tasks
for scenario in ('off','prefix','normal','pause','dnd','night','error','wash','other','sleep','restart','new_task','same_count'):asyncio.run(trial(scenario))
print('Passed 13 simulated cases, including sleeping over multiple cleanings, restart, duplicate prevention')
