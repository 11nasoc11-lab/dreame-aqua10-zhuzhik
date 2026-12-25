"""Unit tests without credentials, audio, Android or Home Assistant."""
import io
import sys
import tarfile
import tempfile
import unittest
from collections import Counter
from pathlib import Path
from unittest.mock import patch

sys.path.insert(0,str(Path(__file__).resolve().parents[1]/'tools'))
from zhuzhik import catalog, check_stock, e


class OfflineTests(unittest.TestCase):
    def test_map(self):
        pools, lines, picks, rows = catalog()
        self.assertEqual(len(lines), 107)
        self.assertEqual(len(pools), 24)
        self.assertEqual(picks['45']['id'], 94)
        self.assertEqual(picks['7']['id'], 33)
        self.assertEqual(Counter(r['policy'] for r in rows),
                         dict(optional=552, keep=28, rotation=36))
        self.assertEqual({r['slot'] for r in rows if r['rotation_slot']=='7'},
                         {'7',*map(str,e.START_ALIASES)})
        self.assertEqual(set(pools['45']),set(range(94,106)))

    def test_cycles(self):
        pools, _, picks, _ = catalog()
        last, used = {}, {}
        for n in range(120):
            for key, ids in pools.items():
                if n % len(ids) == 0:
                    used[key] = set()
                chosen = picks[key]['id']
                self.assertIn(chosen, ids)
                self.assertNotEqual(chosen, last.get(key))
                self.assertNotIn(chosen, used[key])
                used[key].add(chosen)
                last[key] = chosen
            picks = e.choose(pools,picks)

    def test_permitted_speech(self):
        states = {'vacuum.zhuzhik':'cleaning', 'sensor.zhuzhik_task_status':'room_cleaning',
                  'sensor.zhuzhik_status':'room_cleaning','sensor.zhuzhik_error':'no_error',
                  'switch.zhuzhik_dnd':'off','sensor.zhuzhik_self_wash_base_status':'idle',
                  'sensor.zhuzhik_auto_empty_status':'idle','sensor.zhuzhik_stream_status':'idle'}
        for h in range(24):
            self.assertEqual(e.allowed(states.get,h),9<=h<21)
        for key in states:
            self.assertFalse(e.allowed({**states,key:'unavailable'}.get,12))

    def test_timing(self):
        for draws, expected in (([0],None),([1,0],300),([2,600],900)):
            with patch.object(e.secrets,'randbelow',side_effect=draws):
                self.assertEqual(e.delay(),expected)

    def test_reject_foreign(self):
        with tempfile.TemporaryDirectory() as d:
            p = Path(d)/'ru.tar.gz'
            p.write_bytes(b'wrong')
            with self.assertRaises(ValueError):
                check_stock(p)
        with self.assertRaises(ValueError):
            e.validate_clip(b'OggS'+bytes(110),'wrong codec')

    def test_tar_safety(self):
        for key in ('../7.ogg','tts.json','7.ogg'):
            buf = io.BytesIO()
            with tarfile.open(fileobj=buf, mode='w:gz') as src:
                src.addfile(tarfile.TarInfo(key))
            with self.assertRaises(ValueError):
                e.rewrite(buf.getvalue(),{key:b'invalid'})


if __name__ == '__main__':
    unittest.main()
