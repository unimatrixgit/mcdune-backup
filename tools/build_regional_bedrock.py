"""Deterministic additive regional food/art Geyser-v2 build. Standard library only.

Existing mappings are replaced in-place by the separate legacy-updated output;
the additive mapping NEVER repeats a definition from any --existing mapping.
Shared Java model/carrier aliases MUST have identical consumption semantics.
"""
import argparse,copy,hashlib,io,json,re,struct,uuid,zipfile
from collections import defaultdict
from pathlib import Path

ENC='utf-8-sig'
NO_FOOD={'!minecraft:food':{},'!minecraft:consumable':{}}
def read(path):return json.loads(Path(path).read_text(encoding=ENC))
def enc(obj):return (json.dumps(obj,ensure_ascii=False,indent=2,sort_keys=True)+'\n').encode()
def sha(data):return hashlib.sha256(data).hexdigest()
def material(value):return value if ':' in value else 'minecraft:'+value.lower()
def pair(row):return row['model'],material(row['material'])

def food_policy(java_source):
    text=Path(java_source).read_text(encoding=ENC)
    if not all(token in text for token in ['!serving.drink()&&serving.nutrition()>0',
          'Math.min(20,serving.nutrition()+2)','Math.min(20,serving.saturation()+2)']):
        raise ValueError('Unrecognized native food buff policy; inspect before building')
    return 'native-styled-add2-once'

def components(row):
    if row.get('kind','resource')=='resource':return copy.deepcopy(NO_FOOD)
    drink=row['kind']=='drink' or bool(row.get('alcohol'))
    nutrition=row['nutrition'];saturation=row['saturation']
    if nutrition>0 and not drink:nutrition=min(20,nutrition+2);saturation=min(20,saturation+2)
    return {'minecraft:food':{'nutrition':nutrition,'saturation':saturation,
            'can_always_eat':drink or row.get('hydration',0)>0},
            'minecraft:consumable':{'animation':'drink' if drink else 'eat','consume_seconds':1.6}}

def archive(files):
    out=io.BytesIO()
    with zipfile.ZipFile(out,'w',zipfile.ZIP_DEFLATED,compresslevel=9) as z:
        for name,data in sorted(files.items()):
            entry=zipfile.ZipInfo(name,(1980,1,1,0,0,0));entry.compress_type=zipfile.ZIP_DEFLATED
            entry.external_attr=0o644<<16;z.writestr(entry,data)
    return out.getvalue()

class Assets:
    def __init__(self,roots):self.roots=[Path(r) for r in roots];self.used={}
    def get(self,path):
        found=[(r/path).read_bytes() for r in self.roots if (r/path).is_file()]
        if not found:raise ValueError('Missing source asset: '+path)
        if any(b!=found[0] for b in found[1:]):raise ValueError('Conflicting source assets: '+path)
        self.used[path]=sha(found[0]);return found[0]
    def model_texture(self,model,texture_slots=("layer0","cross")):
        ns,local=model.split(':',1);item=read_bytes(self.get(f'assets/{ns}/items/{local}.json'))
        if item['model']['type']!='minecraft:model':raise ValueError('Unsupported item model '+model)
        ns2,mesh=item['model']['model'].split(':',1)
        body=read_bytes(self.get(f'assets/{ns2}/models/{mesh}.json'))
        textures=body.get('textures',{})
        texture=next((textures[slot] for slot in texture_slots if slot in textures),None)
        if not texture or texture.startswith('#'):raise ValueError('Missing explicit icon texture '+model)
        tns,tlocal=texture.split(':',1);png=self.get(f'assets/{tns}/textures/{tlocal}.png')
        if png[:8]!=b'\x89PNG\r\n\x1a\n':raise ValueError('Invalid PNG '+model)
        width,height=struct.unpack('>II',png[16:24])
        if width<1 or height<1 or width&(width-1) or height&(height-1):raise ValueError('Not power-of-two '+model)
        return png,{'width':width,'height':height,'texture':texture,'pngSha256':sha(png)}
def read_bytes(data):return json.loads(data.decode(ENC))

def build(catalogue,contract,java_source,existing,roots,output,source_commit):
    catalogue=Path(catalogue);contract=Path(contract);output=Path(output);output.mkdir(parents=True,exist_ok=True)
    policy=food_policy(java_source);rows=read(catalogue)['items'];art=read(contract)
    ids={r['id']:r for r in rows}
    if len(ids)!=len(rows):raise ValueError('Duplicate canonical item IDs')
    groups=defaultdict(list)
    for row in rows:groups[pair(row)].append(row)
    conflicts=[]
    for key,aliases in groups.items():
        if len({json.dumps(components(r),sort_keys=True) for r in aliases})!=1:
            conflicts.append({'model':key[0],'carrier':key[1],'aliases':[{'id':r['id'],'components':components(r)} for r in aliases]})
    if conflicts:
        (output/'blocked-conflicting-native-models.json').write_bytes(enc(conflicts))
        raise ValueError('Incompatible native aliases; see blocked-conflicting-native-models.json')
    previous={};legacy_outputs=[];legacy_changes=[]
    for path in existing:
        old=read(path);updated=copy.deepcopy(old)
        for carrier,defs in updated['items'].items():
            for d in defs:
                key=d['model'],carrier
                if key in previous:raise ValueError('Duplicate existing definition '+str(key))
                previous[key]=d
                if key in groups:
                    before=copy.deepcopy(d);d['components']=components(groups[key][0])
                    stripped=lambda obj:{k:v for k,v in obj.items() if k!='components'}
                    if stripped(before)!=stripped(d):raise AssertionError('Legacy identity drift')
                    legacy_changes.append({'file':Path(path).name,'model':key[0],'carrier':carrier,'ids':[r['id'] for r in groups[key]],'before':before.get('components'),'after':d['components']})
        name=Path(path).stem+'-updated.json';legacy_outputs.append((name,enc(updated)))
    candidates={k:{'row':v[0],'aliases':[r['id'] for r in v]} for k,v in groups.items() if k not in previous}
    for row in art['items']:
        key=pair(row)
        if key in previous or key in candidates:continue
        if row['id'] in ids and pair(ids[row['id']])!=key:raise ValueError('Art contract drift '+row['id'])
        candidates[key]={'row':row,'aliases':[row['id']]}
    for crop in art['crops']:
        for stage in crop['stages']:
            key=stage['model'],material(crop['displayCarrier'])
            candidates[key]={'row':{'id':crop['id']+'_'+str(stage['age']),'name':crop['id'].replace('_',' ').title()+f" (Stage {stage['age']})",'model':stage['model'],'material':key[1]},'aliases':[]}
    # Native GoldenBuilding uses iron inventory carriers, PAPER for state ItemDisplays.
    gold={'golden_door':'iron_door','golden_trapdoor':'iron_trapdoor','golden_bars':'iron_bars',
          'golden_door_lower':'paper','golden_door_upper':'paper','golden_trapdoor_panel':'paper','golden_bars_post':'paper','golden_bars_arm':'paper'}
    for ident,carrier in gold.items():
        model='dunerealms:building/'+ident;key=model,material(carrier)
        candidates[key]={'row':{'id':ident,'name':ident.replace('_',' ').title(),'model':model,'material':carrier},'aliases':[ident]}
    assets=Assets(roots);mapping={'format_version':2,'items':{}};textures={};files={};records=[];names=[];used_ids=set()
    for (model,carrier),entry in sorted(candidates.items()):
        row=entry['row'];key='dr_regional_'+model.split(':',1)[1].replace('/','_')
        bedrock='dunerealms:regional_'+model.split(':',1)[1].replace('/','_')
        if bedrock in used_ids:raise ValueError('Duplicate output identifier '+bedrock)
        used_ids.add(bedrock);png,detail=assets.model_texture(model)
        iconpath='textures/items/regional/'+model.split(':',1)[1]
        files[iconpath+'.png']=png;textures[key]={'textures':iconpath}
        comp=components(row)
        definition={'type':'definition','model':model,'bedrock_identifier':bedrock,'display_name':row['name'],
                    'bedrock_options':{'icon':key,'allow_offhand':True,'creative_category':'items'},'components':comp}
        mapping['items'].setdefault(carrier,[]).append(definition);names.append('item.'+bedrock+'.name='+row['name'])
        records.append({'model':model,'carrier':carrier,'bedrock_identifier':bedrock,'display_name':row['name'],
                        'aliases':entry['aliases'],'aliasNames':{i:ids[i]['name'] for i in entry['aliases'] if i in ids},'components':comp,**detail})
    pack_id=str(uuid.uuid5(uuid.NAMESPACE_URL,'https://www.dunerealms.com/packs/regional-food-expansion/bedrock/v1'))
    module_id=str(uuid.uuid5(uuid.NAMESPACE_URL,'https://www.dunerealms.com/packs/regional-food-expansion/bedrock/v1/resources'))
    files['manifest.json']=enc({'format_version':2,'header':{'name':'DuneRealms Regional Foods & Cellar','description':'Additive original regional food, seed, crop and golden building artwork.','uuid':pack_id,'version':[1,0,0],'min_engine_version':[1,21,0]},'modules':[{'type':'resources','uuid':module_id,'version':[1,0,0]}]})
    files['textures/item_texture.json']=enc({'resource_pack_name':'dunerealms_regional_foods','texture_name':'atlas.items','texture_data':textures})
    files['texts/en_US.lang']=('\n'.join(names)+'\n').encode()
    files['pack_icon.png']=next(b for n,b in files.items() if n.endswith('.png'))
    rp=archive(files);mp=enc(mapping)
    (output/'DuneRealms-Regional-Foods-Bedrock-v1.mcpack').write_bytes(rp)
    (output/'dunerealms-regional-foods-v2.json').write_bytes(mp)
    for name,data in legacy_outputs:(output/name).write_bytes(data)
    proof={'sourceCommit':source_commit,'catalogueSha256':sha(catalogue.read_bytes()),'nativeSourceSha256':sha(Path(java_source).read_bytes()),'foodPolicy':policy,
           'catalogueItems':len(rows),'uniqueCataloguePairs':len(groups),'additiveDefinitions':len(records),'packUuid':pack_id,'packSha256':sha(rp),'mappingSha256':sha(mp),
           'legacyOutputs':{n:sha(b) for n,b in legacy_outputs},'legacyComponents':legacy_changes,'definitions':records,'sourceAssets':assets.used,'packEntries':{n:sha(b) for n,b in files.items()},
           'limits':['Shared-model aliases use one mapping; aliasNames preserve exact canonical labels; native custom names remain authoritative.','Mappings provide item/crop icons; this helper does not create Bedrock custom 3D block or ItemDisplay geometry.','Existing99 resource pack archive is not modified; install the explicit updated legacy mapping in place of its original.']}
    (output/'manifest-proof.json').write_bytes(enc(proof));return proof

if __name__=='__main__':
    p=argparse.ArgumentParser(description=__doc__);p.add_argument('--catalogue',required=True);p.add_argument('--contract',required=True);p.add_argument('--source-commit',required=True);p.add_argument('--native-food-source',required=True);p.add_argument('--existing',action='append',default=[],required=True);p.add_argument('--assets',action='append',required=True);p.add_argument('--output',required=True);a=p.parse_args()
    result=build(a.catalogue,a.contract,a.native_food_source,a.existing,a.assets,a.output,a.source_commit)
    print(json.dumps({k:result[k] for k in ['catalogueItems','uniqueCataloguePairs','additiveDefinitions','packSha256','mappingSha256','legacyOutputs']}))
