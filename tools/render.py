#!/usr/bin/env python3
"""Convert numbered recordings or use macOS say. Never replace existing output."""
import argparse
import subprocess
from array import array
import sys
import tempfile
from pathlib import Path
from zhuzhik import ROOT, catalog, e

FILTER = ('highpass=f=60,equalizer=f=2900:t=q:w=0.8:g=1.4,'
          'loudnorm=I=-18.7:TP=-2.3:LRA=8,adelay=140:all=1,apad=pad_dur=0.26')


def audible(data, key):
    samples = subprocess.run(['ffmpeg','-v','error','-i','pipe:0','-f','s16le','pipe:1'],
                             input=data, capture_output=True, check=True).stdout
    pcm = array('h', samples)
    if sys.byteorder == 'big':
        pcm.byteswap()
    if len(pcm) < 8000 or max(map(abs, pcm)) < 1000:
        raise ValueError(f'Empty, quiet or very short recording {key}. Check the voice and file.')


def render(args):
    _, lines, _, rows = catalog()
    if args.static:
        texts = {r['slot']: r['base_text'] for r in rows if r['policy']=='optional'}
    else:
        texts = {key: value[2] for key, value in lines.items()}
    keys = args.only or list(texts)
    if set(keys) - texts.keys():
        raise ValueError('Unknown or protected ID')
    output = args.out or ROOT/'local'/('static' if args.static else 'audio')
    output.mkdir(parents=True, exist_ok=True)
    count = 0
    with tempfile.TemporaryDirectory() as tmp:
        for key in keys:
            dest = output/(key+'.ogg')
            if dest.exists():
                data = dest.read_bytes()
                e.validate_clip(data, key)
                audible(data, key)
                continue
            if args.input:
                files = [args.input/(key+'.'+ext) for ext in ('wav','mp3','aiff','ogg','flac','m4a')]
                found = [p for p in files if p.is_file()]
                if len(found) != 1:
                    raise ValueError(f'Provide exactly one recording for {key} in {args.input}')
                src = found[0]
            else:
                if not texts[key].strip():
                    raise ValueError(f'Missing text for {key}')
                src = Path(tmp)/(key+'.aiff')
                script = Path(tmp)/'text.txt'
                script.write_text(texts[key], encoding='utf-8')
                subprocess.run(['say','-v',args.say,'-o',str(src),'-f',str(script)],check=True)
            data = subprocess.check_output(['ffmpeg','-nostdin','-v','error','-i',str(src),
                    '-vn','-map_metadata','-1','-af',FILTER,'-ac','1','-ar','16000',
                    '-c:a','libvorbis','-q:a','3','-f','ogg','pipe:1'])
            e.validate_clip(data, key)
            audible(data, key)
            with dest.open('xb') as f:
                f.write(data)
            count += 1
    print(f'{count} new clips · {len(keys)-count} kept · {output}')


if __name__ == '__main__':
    p = argparse.ArgumentParser(description=__doc__)
    source = p.add_mutually_exclusive_group(required=True)
    source.add_argument('--say', metavar='VOICE')
    source.add_argument('--input', type=Path)
    p.add_argument('--only', nargs='+')
    p.add_argument('--static', action='store_true')
    p.add_argument('--out', type=Path)
    try:
        render(p.parse_args())
    except (ValueError, OSError, subprocess.CalledProcessError) as err:
        p.exit(1, str(err)+'\n')
