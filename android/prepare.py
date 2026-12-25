"""Stage only known build files. Default is an offline player."""
import argparse
import json
import shutil
import sys
import tempfile
from pathlib import Path

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE.parent/'tools'))
from zhuzhik import catalog, dump, e

parser = argparse.ArgumentParser(description=__doc__)
src = parser.add_mutually_exclusive_group(required=True)
src.add_argument('--pack', type=Path, help='Directory created by zhuzhik.py build')
src.add_argument('--audio', type=Path, help='107 OGG files, preview without stock package')
parser.add_argument('--profile', type=Path, help='Private authorized client configuration, only with --pack')
args = parser.parse_args()
out = HERE/'assets'
if out.exists():
    parser.error('Move android/assets to a private folder before staging a new build.')
pools, lines, picks, _ = catalog()
with tempfile.TemporaryDirectory(dir=HERE) as tmp:
    stage = Path(tmp)/'assets'
    (stage/'audio').mkdir(parents=True)
    spec = dict(verified_locate='45', pools=pools, clip_sha256={},
                initial=dict(pack='JZ63', picks=picks, used=False, counter=0))
    folder = args.audio
    if args.pack:
        m = args.pack/'custom_components/zhuzhik_rotation'
        spec = json.loads((m/'approved.json').read_text(encoding='utf-8'))
        if (spec['pools'] != pools or spec['initial']['picks'] != picks or
                json.loads((m/'lines.json').read_text(encoding='utf-8')) != lines):
            parser.error('Catalog changed. Rebuild the voice pack.')
        folder = m/'audio'
        base = (m/'base.tar.gz').read_bytes()
        if e.digest(base) != spec['base_sha256']:
            parser.error('Base checksum mismatch')
        (stage/'base.tar.gz').write_bytes(base)
    for key in lines:
        clip = (folder/(key+'.ogg')).read_bytes()
        e.validate_clip(clip, key)
        digest = e.digest(clip)
        if args.pack and spec['clip_sha256'][key] != digest:
            parser.error('Clip checksum mismatch')
        spec['clip_sha256'][key] = digest
        (stage/'audio'/(key+'.ogg')).write_bytes(clip)
    dump(stage/'lines.json', lines)
    dump(stage/'approved.json', spec)
    shutil.copyfile(HERE.parent/'LICENSE', stage/'LICENSE.txt')
    shutil.copyfile(HERE/'NOTICE.txt', stage/'NOTICE.txt')
    if args.profile:
        if not args.pack:
            parser.error('An online build also requires --pack')
        cfg = json.loads(args.profile.read_text(encoding='utf-8'))
        if (set(cfg) != set('2 4 5 55 65 71 72 73 74 77 79'.split())
                or not all(isinstance(s, str) and s for s in cfg.values())
                or len(cfg['55'].encode()) not in (16, 24, 32) or cfg.get('79') == 'offline-test'):
            parser.error('Expected an authorized client profile, no account information')
        dump(stage/'api.json', cfg)
    stage.rename(out)
print('Private client assets staged' if args.profile else 'Offline listening only')
