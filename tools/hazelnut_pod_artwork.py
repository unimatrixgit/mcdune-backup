"""Append the three authored hazelnut growth sprites without changing existing pack entries."""
import argparse,hashlib,io,json,struct,uuid
from pathlib import Path
from zipfile import ZipFile,ZipInfo,ZIP_DEFLATED
BASELINE='2bbf5bab6f528b6a0807050c8c438538d2df23afdf1fb36b00abeeccf49d9a20'
digest=lambda b:hashlib.sha256(b).hexdigest()
encode=lambda x:(json.dumps(x,ensure_ascii=False,indent=2)+'\n').encode()
def write_archive(files):
 data=io.BytesIO()
 with ZipFile(data,'w',compression=ZIP_DEFLATED,compresslevel=9)as archive:
  for name,value in sorted(files.items()):
   info=ZipInfo(name);info.create_system=0;archive.writestr(info,value,compress_type=ZIP_DEFLATED)
 return data.getvalue()
def build(baseline,source,output):
 if digest(baseline.read_bytes())!=BASELINE:raise ValueError('Not the current immutable shared pack')
 expected=set();entries={};textures={};files={};definitions=[]
 for stage in range(3):
  stem='hazelnut/pod_'+str(stage);root='assets/dunerealms/'
  item=root+'items/'+stem+'.json';model=root+'models/item/'+stem+'.json';texture=root+'textures/'+stem+'.png'
  expected.update([item,model,texture])
  for name in [item,model,texture]:entries[name]=(source/name).read_bytes()
  if json.loads(entries[item])!={'model':{'type':'minecraft:model','model':'dunerealms:item/'+stem}}:raise ValueError('Unexpected item model')
  if json.loads(entries[model])!={'parent':'minecraft:item/generated','textures':{'layer0':'dunerealms:'+stem}}:raise ValueError('Unexpected item geometry')
  png=entries[texture]
  if png[:8]!=b'\x89PNG\r\n\x1a\n'or len(png)<33 or png[25]!=6:raise ValueError('Expected RGBA pod texture')
  width,height=struct.unpack('>II',png[16:24])
  if not 16<=width<=2048 or not 16<=height<=2048:raise ValueError('Unexpected texture dimensions')
  key='dr_hazelnut_pod_'+str(stage);identifier='dunerealms:hazelnut_pod_'+str(stage)
  textures[key]={'textures':'textures/items/'+stem};files['textures/items/'+stem+'.png']=png
  definitions.append({'type':'definition','model':'dunerealms:'+stem,'bedrock_identifier':identifier,'display_name':'Hazelnut pod','bedrock_options':{'icon':key,'creative_category':'items'}})
 actual={f.relative_to(source).as_posix()for f in source.rglob('*')if f.is_file()}
 if actual!=expected:raise ValueError('Unexpected authored overlay paths')
 output.mkdir(parents=True,exist_ok=True)
 with ZipFile(baseline)as old:
  if len(old.namelist())!=len(set(old.namelist()))or set(entries)&set(old.namelist()):raise ValueError('Existing art entry conflict')
  before={i.filename:digest(old.read(i))for i in old.infolist()if not i.is_dir()}
  with ZipFile(output/'network-hazelnut-pods.zip','x')as new:
   for info in old.infolist():new.writestr(info,old.read(info))
   for name,value in sorted(entries.items()):
    info=ZipInfo(name);info.create_system=0;new.writestr(info,value)
 with ZipFile(output/'network-hazelnut-pods.zip')as new:
  if any(digest(new.read(name))!=value for name,value in before.items()):raise ValueError('Original entry drift')
 url='https://www.dunerealms.com/packs/hazelnut-pods/bedrock/v1'
 files['manifest.json']=encode({'format_version':2,'header':{'name':'DuneRealms Hazelnut Pods','description':'Three stages of hazelnut growth on Caladan oak','uuid':str(uuid.uuid5(uuid.NAMESPACE_URL,url)),'version':[1,0,0],'min_engine_version':[1,21,0]},'modules':[{'type':'resources','uuid':str(uuid.uuid5(uuid.NAMESPACE_URL,url+'/resources')),'version':[1,0,0]}]})
 files['textures/item_texture.json']=encode({'resource_pack_name':'dunerealms_hazelnut_pods','texture_name':'atlas.items','texture_data':textures})
 files['texts/en_US.lang']=b'item.dunerealms:hazelnut_pod_0.name=Young Hazelnut Pod\nitem.dunerealms:hazelnut_pod_1.name=Growing Hazelnut Pod\nitem.dunerealms:hazelnut_pod_2.name=Ripe Hazelnut Pod\n'
 mapping=encode({'format_version':2,'items':{'minecraft:cocoa_beans':definitions}})
 pack=write_archive(files);(output/'DuneRealms-Hazelnut-Pods-Bedrock-v1.mcpack').write_bytes(pack);(output/'dunerealms-hazelnut-pods-v2.json').write_bytes(mapping)
 network=(output/'network-hazelnut-pods.zip').read_bytes()
 proof={'previousEntriesUnchanged':len(before),'added':{n:digest(b)for n,b in entries.items()},'packSha256':digest(network),'packSha1':hashlib.sha1(network).hexdigest(),'bedrockSha256':digest(pack),'mappingSha256':digest(mapping)}
 (output/'hazelnut-artwork-proof.json').write_bytes(encode(proof));return proof
if __name__=='__main__':
 p=argparse.ArgumentParser(description=__doc__);p.add_argument('baseline',type=Path);p.add_argument('source',type=Path);p.add_argument('output',type=Path);a=p.parse_args();print(json.dumps(build(a.baseline,a.source,a.output)))
