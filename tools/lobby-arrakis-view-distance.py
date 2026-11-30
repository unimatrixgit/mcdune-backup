"""Set only Lobby's lobby_arrakis view-distance to twenty chunks."""
import argparse,datetime,hashlib,json,os,re,stat,subprocess,tempfile
from pathlib import Path
ROOT=Path('/opt/dunerealms/lobby')
UNIT='dune-lobby.service'
def sha(data):return hashlib.sha256(data).hexdigest()
def patch(data):
 lines=data.decode('utf-8').splitlines(keepends=True)
 starts=[i for i,l in enumerate(lines) if re.fullmatch(r'world-settings:\s*\r?\n?',l)]
 if len(starts)!=1:raise ValueError('Expected one world-settings section')
 start=starts[0]+1;end=next((i for i in range(start,len(lines)) if re.match(r'^[^ #\r\n]',lines[i])),len(lines))
 worlds=[i for i in range(start,end) if re.fullmatch(r'  lobby_arrakis:\s*\r?\n?',lines[i])]
 if len(worlds)>1:raise ValueError('Duplicate lobby_arrakis section')
 newline='\r\n' if '\r\n' in data.decode() else '\n'
 if worlds:
  a=worlds[0]+1;b=next((i for i in range(a,end) if re.match(r'^  [^ #\r\n]',lines[i])),end)
  values=[i for i in range(a,b) if re.match(r'^    view-distance:',lines[i])]
  if len(values)>1:raise ValueError('Duplicate world view-distance')
  if values:
   at=values[0];m=re.fullmatch(r'    view-distance: (default|[0-9]+)\s*\r?\n?',lines[at])
   if not m:raise ValueError('Unsupported world view-distance value')
   previous=m[1];lines[at]='    view-distance: 20'+newline
  else:previous='inherited';lines.insert(a,'    view-distance: 20'+newline)
 else:previous='inherited';lines[end:end]=['  lobby_arrakis:'+newline,'    view-distance: 20'+newline]
 return ''.join(lines).encode('utf-8'),previous
def control(*args):return subprocess.run(['systemctl',*args],capture_output=True,text=True,check=False)
def write(path,data,meta):
 fd,name=tempfile.mkstemp(prefix='.view-distance-',dir=path.parent)
 try:
  with os.fdopen(fd,'wb') as f:f.write(data);f.flush();os.fsync(f.fileno())
  os.chmod(name,stat.S_IMODE(meta.st_mode));os.chown(name,meta.st_uid,meta.st_gid);os.replace(name,path)
 finally:Path(name).unlink(missing_ok=True)
def main():
 parser=argparse.ArgumentParser(description=__doc__);parser.add_argument('--apply',action='store_true');args=parser.parse_args()
 target=ROOT/'spigot.yml';world=ROOT/'lobby_base/dimensions/minecraft/lobby_arrakis'
 if target.is_symlink() or not target.is_file() or not world.is_dir() or world.is_symlink():raise ValueError('Verified Lobby world/config missing')
 before=target.read_bytes();after,previous=patch(before);meta=target.stat()
 result={'world':'lobby_arrakis','viewDistance':20,'previousOverride':previous,'beforeSha256':sha(before),'afterSha256':sha(after),'applied':False}
 if args.apply and before!=after:
  state=control('show',UNIT,'--property=ActiveState','--value').stdout.strip()
  if state not in ('active','inactive'):raise ValueError('Lobby service is in transition')
  active=state=='active';directory=Path('/var/lib/dunerealms-operations/lobby-arrakis-view-distance')/datetime.datetime.now(datetime.timezone.utc).strftime('%Y%m%dT%H%M%SZ');directory.mkdir(parents=True,mode=0o700)
  saved=directory/'spigot-before.yml';saved.write_bytes(before);saved.chmod(0o600)
  if active and (control('stop',UNIT).returncode or control('show',UNIT,'--property=ActiveState','--value').stdout.strip()!='inactive'):raise RuntimeError('Lobby did not stop')
  try:
   if target.read_bytes()!=before:raise RuntimeError('Spigot config changed after planning')
   write(target,after,meta)
   if active and control('start',UNIT).returncode:raise RuntimeError('Lobby start failed')
   result.update(applied=True,receipt=str(directory/'receipt.json'))
  except Exception:
   control('stop',UNIT);write(target,before,meta)
   if active:control('start',UNIT)
   raise
  (directory/'receipt.json').write_text(json.dumps(result,indent=2))
 print(json.dumps(result,indent=2))
if __name__=='__main__':main()
