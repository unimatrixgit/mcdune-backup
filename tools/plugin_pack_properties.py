"""Receipt-backed changes to only the four server-owned resource-pack properties."""
import hashlib
import json
from pathlib import Path
import shutil
from plugin_fleet_rollback import metadata,restore_metadata
from plugin_menu_pack import menu_url

KEYS=('resource-pack','resource-pack-sha1','resource-pack-id','require-resource-pack')
def digest(path):return hashlib.sha256(Path(path).read_bytes()).hexdigest()
def fields(payload):
    result={}
    for line in payload.decode('utf-8').splitlines():
        if not line.strip() or line.lstrip().startswith(('#','!')):continue
        key,sep,value=line.partition('=')
        if not sep:raise ValueError('Unsupported properties line; operator review required')
        result[key.strip()]=value.replace('\\:',':').replace('\\=','=')
    return result
def semantic_hash(values):return hashlib.sha256(json.dumps(values,sort_keys=True,separators=(',',':')).encode()).hexdigest()
def rewrite(payload,changes):
    original=fields(payload);lines=[];seen=set()
    for line in payload.decode('utf-8').splitlines():
        key=line.partition('=')[0].strip()
        if key in changes and not line.lstrip().startswith(('#','!')):
            if key not in seen:lines.append(key+'='+changes[key].replace(':','\\:'));seen.add(key)
        else:lines.append(line)
    lines.extend(key+'='+value.replace(':','\\:') for key,value in changes.items() if key not in seen)
    result=('\n'.join(lines)+'\n').encode();expected=dict(original,**changes)
    if fields(result)!=expected:raise ValueError('Unexpected properties change')
    return result
def plan(root,data):
    if not data.get('unified'):return None
    path=Path(root)/'server.properties'
    if path.is_symlink():raise ValueError('Symlinked server properties require review')
    previous=fields(path.read_bytes());changes=dict(zip(KEYS,(menu_url(data['sourceCommit'],True),data['sha1'],data['packId'],'true')))
    updated=rewrite(path.read_bytes(),changes)
    return {'changes':changes,'previousSha256':digest(path),'previousMetadata':metadata(path),'previousFieldsSha256':semantic_hash(previous),'candidateFieldsSha256':semantic_hash(fields(updated))}
def preflight(root,item):
    if item and ((Path(root)/'server.properties').is_symlink() or digest(Path(root)/'server.properties')!=item['previousSha256'] or metadata(Path(root)/'server.properties')!=item['previousMetadata']):raise ValueError('Server properties changed after planning')
def backup(root,directory,item):
    if not item:return
    saved=Path(directory)/'server.properties';shutil.copy2(Path(root)/'server.properties',saved)
    if digest(saved)!=item['previousSha256']:raise ValueError('Properties backup differs')
def install(root,item):
    if not item:return
    preflight(root,item);target=Path(root)/'server.properties';target.write_bytes(rewrite(target.read_bytes(),item['changes']));restore_metadata(target,item['previousMetadata'])
    if semantic_hash(fields(target.read_bytes()))!=item['candidateFieldsSha256']:raise ValueError('Written properties differ')
def verify_rollback(root,directory,item):
    if not item:return True
    saved=Path(directory)/'server.properties';target=Path(root)/'server.properties'
    if not saved.is_file() or saved.is_symlink() or digest(saved)!=item['previousSha256']:raise ValueError('Properties rollback backup differs')
    if target.is_symlink():raise ValueError('Symlinked current server properties')
    current=semantic_hash(fields(target.read_bytes()))
    if current not in (item['previousFieldsSha256'],item['candidateFieldsSha256']):raise ValueError('Properties changed since deployment; rollback would overwrite newer changes')
    return current==item['previousFieldsSha256'] and metadata(target)==item['previousMetadata']
def restore(root,directory,item):
    if not item:return
    verify_rollback(root,directory,item);target=Path(root)/'server.properties';shutil.copy2(Path(directory)/'server.properties',target);restore_metadata(target,item['previousMetadata'])
    if digest(target)!=item['previousSha256'] or metadata(target)!=item['previousMetadata']:raise ValueError('Restored properties differ')
