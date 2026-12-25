import tarfile,json,pathlib
root=pathlib.Path('assets')
for i in [0,1,9]:
 picks=json.load(open(f'build/{i}.json'))['picks']
 with tarfile.open(f'build/{i}.tar.gz') as z,tarfile.open(root/'base.tar.gz') as oz:
  assert z.getnames()==oz.getnames() and len(z.getnames())==622
  for f in z.getnames():
   k=f.split('.')[0]
   if k in '9 56 57 105 126 129 130 133 134 135 136 280'.split():k='7'
   if k in picks:expected=(root/f"audio/{picks[k]['id']}.ogg").read_bytes()
   else:expected=oz.extractfile(f).read()
   assert z.extractfile(f).read()==expected
print('622 members checked in each of 3 archives')
