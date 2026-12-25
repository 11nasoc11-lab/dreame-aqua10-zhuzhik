#!/usr/bin/env python3
"""Build a private voice pack offline. No robot, account or network calls."""
import argparse
import csv
import hashlib
import json
import shutil
import sys
import tarfile
import tempfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
MODULE = ROOT/'custom_components/zhuzhik_rotation'
sys.path.insert(0, str(MODULE))
import engine as e

STOCK = 'dcf959b0f186b0c9933b5a40acecc56f870f6e2236dbbf56fa5f2a4256b736f1'


def dump(path, value):
    path.write_text(json.dumps(value, ensure_ascii=False, indent=2)+'\n', encoding='utf-8')


def catalog():
    groups = json.loads((ROOT/'catalog/rotation.json').read_text(encoding='utf-8'))
    pools, lines, picks = {}, {}, {}
    for group in groups:
        key = str(group['slot'])
        ids = [row['id'] for row in group['lines']]
        first = group['first']
        if key in pools or first not in ids or len(ids) < 2:
            raise ValueError('Invalid event or starting choice')
        pools[key] = ids
        picks[key] = {'id':first, 'left':[i for i in ids if i != first]}
        for row in group['lines']:
            if str(row['id']) in lines or not row['text'].strip():
                raise ValueError('Duplicate ID or empty line')
            lines[str(row['id'])] = [row['label'], group['event'], row['text']]
    if set(pools) != set(map(str, e.SLOTS)) or set(lines) != set(map(str, e.TRACKS)):
        raise ValueError('Expected 24 pools and 107 recording IDs')
    with (ROOT/'catalog/events.csv').open(encoding='utf-8', newline='') as f:
        rows = list(csv.DictReader(f))
    if len(rows) != 616 or len({int(r['slot']) for r in rows}) != 616:
        raise ValueError('Invalid slot catalog')
    for row in rows:
        k = row['slot']
        expected = '7' if int(k) in e.START_ALIASES else k if k in pools else ''
        if row['rotation_slot'] != expected or (row['policy']=='rotation') != bool(expected):
            raise ValueError(f'Wrong mapping for slot {k}')
    return pools, lines, picks, rows


def check_stock(path):
    if path.stat().st_size != 10242843 or e.digest(path.read_bytes()) != STOCK:
        raise ValueError('Unknown RU archive. Check the model and revision. No output written.')
    rows = catalog()[3]
    with tarfile.open(path) as src:
        names = src.getnames()
        if len(names) != 622 or set(names) != e.META | {r['slot']+'.ogg' for r in rows}:
            raise ValueError('Files do not match catalog')
    print('RU · r9547h · SHA-256 OK · 616 OGG + 6 service files')


def build(args):
    check_stock(args.stock)
    pools, lines, picks, rows = catalog()
    if args.counter < 0:
        raise ValueError('Use the current completed cleaning count')
    if args.out.exists():
        raise ValueError('Output exists. Choose a new --out directory.')
    base = args.stock.read_bytes()
    changes = {}
    if args.static:
        if not args.static.is_dir():
            raise ValueError('Missing static clip directory')
        allowed = {r['slot']+'.ogg' for r in rows if r['policy']=='optional'}
        changes = {f.name:f.read_bytes() for f in args.static.glob('*.ogg')}
        if not changes or changes.keys()-allowed:
            raise ValueError('Use only optional OGG slots in --static')
    # Strip PAX records for the fixed-header Android reader, preserve file contents.
    base = e.rewrite(base, changes)
    args.out.parent.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(dir=args.out.parent) as temp:
        result = Path(temp)/'result'
        target = result/'custom_components/zhuzhik_rotation'
        (target/'audio').mkdir(parents=True)
        for name in ('__init__.py','manifest.json','engine.py'):
            shutil.copyfile(MODULE/name, target/name)
        shutil.copyfile(ROOT/'LICENSE', target/'LICENSE')
        (target/'base.tar.gz').write_bytes(base)
        hashes = {}
        for key in lines:
            clip = (args.audio/(key+'.ogg')).read_bytes()
            e.validate_clip(clip, key)
            hashes[key] = e.digest(clip)
            (target/'audio'/(key+'.ogg')).write_bytes(clip)
        spec = dict(verified_locate='45', pools=pools, base_sha256=e.digest(base), clip_sha256=hashes,
                    initial=dict(pack='JZ63', picks=picks, used=False, counter=args.counter))
        dump(target/'approved.json', spec)
        dump(target/'lines.json', lines)
        blob = e.assemble(picks, target)
        (result/'JZ63.tar.gz').write_bytes(blob)
        dump(result/'checksums.json', dict(model='dreame.vacuum.r9547h', firmware='4.3.9_3955',
            lang_id='JZ63', size=len(blob), sha256=e.digest(blob), md5=hashlib.md5(blob).hexdigest()))
        result.rename(args.out)
    print(f'{args.out}/JZ63.tar.gz · {len(blob)} bytes. Nothing sent to the robot.')


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    cmd = parser.add_subparsers(dest='cmd', required=True)
    d = cmd.add_parser('demo')
    d.add_argument('--slot', type=int, default=7)
    d.add_argument('--runs', type=int, default=6)
    cmd.add_parser('audit').add_argument('stock', type=Path)
    cmd.add_parser('list')
    b = cmd.add_parser('build')
    b.add_argument('--stock', required=True, type=Path)
    b.add_argument('--audio', type=Path, default=ROOT/'local/audio')
    b.add_argument('--static', type=Path)
    b.add_argument('--out', type=Path, default=ROOT/'dist')
    b.add_argument('--counter', type=int, required=True)
    args = parser.parse_args()
    if args.cmd=='audit':
        return check_stock(args.stock)
    if args.cmd=='build':
        return build(args)
    pools, lines, picks, rows = catalog()
    print(f'{len(rows)} OGG · {len(pools)} групп · {len(lines)} реплик')
    if args.cmd=='list':
        for k, ids in pools.items():
            print(f"{k}.ogg · {lines[str(ids[0])][1]} · {len(ids)}")
        return
    if str(args.slot) not in pools or not 1 <= args.runs <= 1000:
        parser.error('Choose a listed slot and 1..1000 runs.')
    for run in range(args.runs):
        label,event,text = lines[str(picks[str(args.slot)]['id'])]
        print(f'{run+1:2}  {event} · № {label}  {text}')
        picks = e.choose(pools,picks)


if __name__ == '__main__':
    try:
        main()
    except (ValueError, OSError, tarfile.TarError) as err:
        sys.exit(str(err))
