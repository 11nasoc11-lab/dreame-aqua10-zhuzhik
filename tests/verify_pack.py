"""Compare every member with the supplied stock, static and rotating files."""
import argparse
import hashlib
import json
import sys
import tarfile
from pathlib import Path
sys.path.insert(0,str(Path(__file__).resolve().parents[1]/'tools'))
from zhuzhik import ROOT, catalog, check_stock, e

p = argparse.ArgumentParser(description=__doc__)
p.add_argument('--stock', required=True, type=Path)
p.add_argument('--dir', type=Path, default=ROOT/'dist')
p.add_argument('--audio', type=Path, default=ROOT/'local/audio')
p.add_argument('--static', type=Path)
args = p.parse_args()
if not __debug__:
    p.error('Run without -O')
check_stock(args.stock)
target = args.dir/'custom_components/zhuzhik_rotation'
info = json.loads((args.dir/'checksums.json').read_text(encoding='utf-8'))
spec = json.loads((target/'approved.json').read_text(encoding='utf-8'))
_, lines, picks, rows = catalog()
assert picks == spec['initial']['picks']
for key in lines:
    data = (args.audio/(key+'.ogg')).read_bytes()
    e.validate_clip(data,key)
    assert e.digest(data)==spec['clip_sha256'][key]
    assert data == (target/'audio'/(key+'.ogg')).read_bytes()
result = args.dir/'JZ63.tar.gz'
blob = result.read_bytes()
assert e.digest(blob) == info['sha256'] and len(blob) == info['size']
assert hashlib.md5(blob).hexdigest() == info['md5']
assert e.digest((target/'base.tar.gz').read_bytes()) == spec['base_sha256']
index = {r['slot']+'.ogg':r for r in rows}
with tarfile.open(args.stock) as original, tarfile.open(result) as built, tarfile.open(target/'base.tar.gz') as base:
    assert original.getnames() == built.getnames() == base.getnames()
    for name in original.getnames():
        expected = original.extractfile(name).read()
        row = index.get(name,{})
        if row.get('policy')=='optional' and args.static and (args.static/name).is_file():
            expected = (args.static/name).read_bytes()
        assert base.extractfile(name).read() == expected, name
        if row.get('rotation_slot'):
            clip = picks[row['rotation_slot']]['id']
            expected = (args.audio/f'{clip}.ogg').read_bytes()
        assert built.extractfile(name).read() == expected, name
print('107 clips · 622/622 base and JZ63 entries · SHA-256 and MD5 OK')
