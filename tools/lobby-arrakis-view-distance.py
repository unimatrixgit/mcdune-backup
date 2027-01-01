"""Set only Lobby's lobby_arrakis view-distance to twenty chunks."""
import argparse,datetime,hashlib,json,os,re,stat,subprocess,tempfile
from pathlib import Path
ROOT=Path('/opt/dunerealms/lobby')
RECEIPT_ROOT=Path('/var/lib/dunerealms-operations/lobby-arrakis-view-distance')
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
def properties(data):
 text=data.decode('utf-8');values=list(re.finditer(r'^view-distance=([0-9]+)(\r?$)',text,re.M))
 if len(values)!=1:raise ValueError('Expected one server view-distance property')
 value=values[0];return (text[:value.start(1)]+'20'+text[value.end(1):]).encode(),int(value[1])
def pin_default(data,distance):
 lines=data.decode().splitlines(keepends=True);starts=[i for i,l in enumerate(lines) if re.fullmatch(r'  default:\s*\r?\n?',l)]
 if len(starts)!=1:raise ValueError('Expected one default world configuration')
 a=starts[0]+1;b=next((i for i in range(a,len(lines)) if re.match(r'^(?:[^ #\r\n]|  [^ #\r\n])',lines[i])),len(lines));values=[i for i in range(a,b) if re.match(r'^    view-distance:',lines[i])]
 if len(values)>1:raise ValueError('Duplicate default view-distance')
 newline='\r\n' if '\r\n' in data.decode() else '\n'
 if values:
  i=values[0];m=re.fullmatch(r'    view-distance: (default|[0-9]+)\s*\r?\n?',lines[i])
  if not m:raise ValueError('Unsupported default view-distance')
  if m[1]=='default':lines[i]=f'    view-distance: {distance}'+newline
 else:lines.insert(a,f'    view-distance: {distance}'+newline)
 return ''.join(lines).encode()
def write(path,data,meta):
 fd,name=tempfile.mkstemp(prefix='.view-distance-',dir=path.parent)
 try:
  with os.fdopen(fd,'wb') as f:f.write(data);f.flush();os.fsync(f.fileno())
  os.chmod(name,stat.S_IMODE(meta.st_mode));os.chown(name,meta.st_uid,meta.st_gid);os.replace(name,path)
 finally:Path(name).unlink(missing_ok=True)
def main():
 parser=argparse.ArgumentParser(description=__doc__);parser.add_argument('--apply',action='store_true');args=parser.parse_args()
 target=ROOT/'spigot.yml';props=ROOT/'server.properties';world=ROOT/'lobby_base/dimensions/minecraft/lobby_arrakis'
 if any(p.is_symlink() or not p.is_file() for p in (target,props)) or not world.is_dir() or world.is_symlink():raise ValueError('Verified Lobby world/config missing')
 before=target.read_bytes();prop_before=props.read_bytes();prop_after,old_global=properties(prop_before);after,previous=patch(before);after=pin_default(after,old_global)
 changes=[(target,before,after,target.stat()),(props,prop_before,prop_after,props.stat())]
 result={'world':'lobby_arrakis','viewDistance':20,'serverPropertiesViewDistance':20,'otherWorldDefaultPreserved':old_global,'previousOverride':previous,'beforeSha256':sha(before),'afterSha256':sha(after),'propertiesBeforeSha256':sha(prop_before),'propertiesAfterSha256':sha(prop_after),'applied':False}
 if args.apply and any(old!=new for _,old,new,_ in changes):
  state=control('show',UNIT,'--property=ActiveState','--value').stdout.strip()
  if state not in ('active','inactive','failed'):raise ValueError('Lobby service is in transition')
  active=state in ('active','failed');directory=RECEIPT_ROOT/datetime.datetime.now(datetime.timezone.utc).strftime('%Y%m%dT%H%M%SZ');directory.mkdir(parents=True,mode=0o700)
  for path,old,_,_ in changes:
   saved=directory/(path.name+'.before');saved.write_bytes(old);saved.chmod(0o600)
  if active and (control('stop',UNIT).returncode or control('show',UNIT,'--property=ActiveState','--value').stdout.strip() not in ('inactive','failed')):raise RuntimeError('Lobby did not stop')
  if any(path.read_bytes()!=old for path,old,_,_ in changes):
   if active:control('start',UNIT)
   raise RuntimeError('Lobby configuration changed after planning; no files written')
  written=[]
  try:
   for path,old,new,meta in changes:
    write(path,new,meta);written.append((path,old,meta))
   if active and control('start',UNIT).returncode:raise RuntimeError('Lobby start failed')
   result.update(applied=True,receipt=str(directory/'receipt.json'))
  except Exception:
   control('stop',UNIT)
   for path,old,meta in written:write(path,old,meta)
   if active:control('start',UNIT)
   raise
  (directory/'receipt.json').write_text(json.dumps(result,indent=2))
 print(json.dumps(result,indent=2))
if __name__=='__main__':main()
