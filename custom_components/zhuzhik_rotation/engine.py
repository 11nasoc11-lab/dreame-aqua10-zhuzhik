"""Pure rotation logic and writer shared by the CLI and Home Assistant."""
import hashlib
import io
import json
import secrets
import tarfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent
START_ALIASES = (9, 56, 57, 105, 126, 129, 130, 133, 134, 135, 136, 280)
SLOTS = {7, 12, 40, 41, 45, 106, 107, 110, *range(492, 508)}
TRACKS = {*range(1, 106),181,182,183} - {18}
META = {'dmr_audio.json','first_audio.json','mini_broad.json','time.txt','tts.json','voice_mapping.json'}


def allowed(get, hour):
    return (9 <= hour < 21 and get('vacuum.zhuzhik') == 'cleaning'
            and get('sensor.zhuzhik_task_status') in ('cleaning','room_cleaning','zone_cleaning')
            and get('sensor.zhuzhik_status') in ('cleaning','room_cleaning','zone_cleaning')
            and get('sensor.zhuzhik_error') == 'no_error'
            and get('switch.zhuzhik_dnd') == 'off'
            and get('sensor.zhuzhik_self_wash_base_status') == 'idle'
            and get('sensor.zhuzhik_auto_empty_status') == 'idle'
            and get('sensor.zhuzhik_stream_status') == 'idle')


def delay():
    return None if secrets.randbelow(3) == 0 else 300 + secrets.randbelow(601)


def choose(pools, prev):
    selected = {}
    for key, ids in pools.items():
        last = prev.get(key, {}).get('id')
        bag = [i for i in prev.get(key, {}).get('left', []) if i in ids and i != last]
        if not bag:
            bag = list(ids)
        pick = secrets.choice([i for i in bag if i != last] or bag)
        selected[key] = {'id': pick, 'left': [i for i in bag if i != pick]}
    return selected


def digest(data):
    return hashlib.sha256(data).hexdigest()


def validate_clip(data, label):
    if (not 100 <= len(data) <= 500000 or data[:4] != b'OggS'
            or data[28:35] != b'\x01vorbis' or data[39] != 1
            or int.from_bytes(data[40:44], 'little') != 16000):
        raise ValueError(f'{label} requires Ogg Vorbis, 16 kHz, mono, up to 500000 bytes')


def rewrite(base, replacements):
    """Use only the original flat filenames and metadata. Never extract to disk."""
    changes = dict(replacements)
    buf = io.BytesIO()
    seen = set()
    with tarfile.open(fileobj=io.BytesIO(base), mode='r:gz') as src, \
         tarfile.open(fileobj=buf, mode='w:gz', format=tarfile.USTAR_FORMAT, compresslevel=1) as dst:
        for member in src:
            name = member.name
            valid = name in META or (name.endswith('.ogg') and name[:-4].isascii() and name[:-4].isdigit())
            if (not valid or name in seen or not member.isfile() or not 0 <= member.size <= 4000000
                    or len(seen) >= 622):
                raise ValueError('Unexpected archive member')
            seen.add(name)
            if name in changes:
                if name in META:
                    raise ValueError('Cannot change service files')
                data = changes.pop(name)
                validate_clip(data, name)
            else:
                data = src.extractfile(member).read()
            member.size = len(data)
            dst.addfile(member, io.BytesIO(data))
    if len(seen) != 622 or not META <= seen or changes:
        raise ValueError('Unexpected file set')
    blob = buf.getvalue()
    if not 10000000 <= len(blob) <= 12500000:
        raise ValueError(f'Outside project size guard (10000000..12500000 bytes): {len(blob)}')
    return blob


def assemble(picks, root=ROOT):
    data = json.loads((root/'approved.json').read_text(encoding='utf-8'))
    base = (root/'base.tar.gz').read_bytes()
    if digest(base) != data['base_sha256']:
        raise ValueError('Unexpected base archive')
    if set(picks) != set(map(str, SLOTS)):
        raise ValueError('Unexpected selection')
    replacements = {}
    for key, chosen in picks.items():
        clip = chosen['id']
        if clip not in TRACKS or clip not in data['pools'][key]:
            raise ValueError('Invalid track')
        payload = (root/'audio'/f'{clip}.ogg').read_bytes()
        if digest(payload) != data['clip_sha256'][str(clip)]:
            raise ValueError(f'Changed track {clip}. Rebuild first.')
        replacements[f'{key}.ogg'] = payload
    for alias in START_ALIASES:
        replacements[f'{alias}.ogg'] = replacements['7.ogg']
    return rewrite(base, replacements)
