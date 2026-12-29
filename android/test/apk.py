from pathlib import Path
import zipfile,hashlib,json
out=Path('build/out')
apk=out/'Zhuzhik.apk'
with zipfile.ZipFile(apk) as z:
    assert z.testzip() is None
    files=[f for f in Path("assets").rglob("*") if f.is_file()]
    assert z.read('assets/LICENSE.txt') == Path('../LICENSE').read_bytes()
    assert z.read('assets/NOTICE.txt') == Path('NOTICE.txt').read_bytes()
    assert len(files) in (112,113,114) and {f.as_posix() for f in files}=={f for f in z.namelist() if f.startswith('assets/')}
    sections=json.loads(z.read('assets/sections.json'))
    events=[k for group in sections.values() for k in group]
    assert len(events)==24 and set(events)==set(json.loads(z.read('assets/approved.json'))['pools'])
    assert not any(n.startswith('res/raw/local_') for n in z.namelist())
    for name in ['res/drawable/icon.xml','res/drawable-v33/icon.xml']:
        assert name in z.namelist()
    for f in files:
        assert z.read(f.as_posix())==f.read_bytes()
        if f.suffix=='.ogg':
            assert z.getinfo(f.as_posix()).compress_type==0
    assert len(list(Path('assets/audio').glob('*.ogg')))==107
    assert not any(f.endswith(('.jks','.pem','.key','.prefs')) or f.startswith(('private/','.storage/','work/')) for f in z.namelist())
    for name in ('Main','Boot','Control','Dreame','Voice','Safe','Share','Robot','Rotation','CloudRoute','Routes','Alerts','Notices'):
        assert ('Lhome/zhuzhik/community/'+name+';').encode() in z.read('classes.dex')
    assert all(not x in z.read('classes.dex') for x in [b'@gmail.com',b'/Users/',b'/storage/emulated/',b'127.0.0.1:8123'])
    assert hashlib.sha256(apk.read_bytes()).hexdigest()==(out/'SHA256.txt').read_text().split()[0]
    print('APK verified: classes, exact 107 clips, data files, no signing key, checksum. Size',apk.stat().st_size)
