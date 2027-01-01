from pathlib import Path
import zipfile,hashlib,sys,json
base=Path(sys.argv[1])
assert hashlib.sha256(base.read_bytes()).hexdigest()=='2ad1f2d998b31849f09f0cd37bb3d17b34d61320f35b668af9b71ee03eba4c41'
root=Path('network/resource-pack/central/overlay')
with zipfile.ZipFile(base) as z,zipfile.ZipFile(sys.argv[2],'w') as dest:
 for k in z.namelist():
  dest.writestr(zipfile.ZipInfo(k),z.read(k))
 for name in ['splitter_mk3','splitter_rim']:
  for sub in ['items','models/block']:
   k=f'assets/dunerealms/{sub}/{name}.json'
   b=(root/k).read_bytes().replace(b'\r\n',b'\n')
   json.loads(b)
   dest.writestr(zipfile.ZipInfo(k),b)
print(hashlib.sha1(Path(sys.argv[2]).read_bytes()).hexdigest())
