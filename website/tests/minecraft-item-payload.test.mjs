import test from 'node:test';import assert from 'node:assert/strict';import {readFileSync}from'node:fs';import {gzipSync}from'node:zlib';
import {decodeMinecraftPayload,minecraftItemMetadata,minecraftItemOrigin,minecraftText,publicMinecraftListing}from'../node/minecraft-item-payload.mjs';import{publicItemMetadata}from'../worker/public-item-metadata.mjs';import{itemLoreModel}from'../control-panel/public/item-lore-model.mjs';
const fixture=JSON.parse(readFileSync(new URL('./fixtures/native-memorial-bone.json',import.meta.url)));
function textTag(value){const data=Buffer.from(value),size=Buffer.alloc(2);size.writeUInt16BE(data.length);return Buffer.concat([size,data]);}
function compound(value){return Buffer.concat([...Object.entries(value).map(([name,row])=>{const type=typeof row==='string'?8:10;return Buffer.concat([Buffer.from([type]),textTag(name),type===8?textTag(row):compound(row)]);}),Buffer.from([0])]);}
function itemPayload(components,material='wooden_shovel'){return gzipSync(Buffer.concat([Buffer.from([10]),textTag(''),compound({id:'minecraft:'+material,components})])).toString('base64');}

test('Salusa remains an exact native creation origin without changing the existing House decision catalogue',()=>{
 const payload=itemPayload({'minecraft:custom_data':{PublicBukkitValues:{'dunerealms:origin_world':'salusa_secundus'}}},'stone');
 assert.equal(minecraftItemOrigin(payload,'STONE'),'salusa_secundus');
 assert.equal(publicItemMetadata({creationWorld:'salusa_secundus'}).creationWorld,'salusa_secundus');
 assert.equal(minecraftItemOrigin(payload,'DIAMOND'),null);
});

test('existing ordinary resource listings show current availability grades while custom items retain their identity',()=>{
 const old={'dunerealms:quality':'rare','dunerealms:equipment_mark':'7','dunerealms:item_class':'resource'};
 const ordinary=itemPayload({'minecraft:custom_data':{PublicBukkitValues:old}},'iron_ingot');
 assert.equal(minecraftItemMetadata(ordinary,'IRON_INGOT').quality,'common');assert.equal(minecraftItemMetadata(ordinary,'IRON_INGOT').equipmentMark,2);
 const custom=itemPayload({'minecraft:custom_data':{PublicBukkitValues:{...old,'executableitems:ei-id':'registered-custom-metal'}}},'iron_ingot');
 assert.equal(minecraftItemMetadata(custom,'IRON_INGOT').quality,'rare');assert.equal(minecraftItemMetadata(custom,'IRON_INGOT').equipmentMark,7);
});
test('real Bukkit bone survives both Exchange boundaries without exposing serialized identity',()=>{const row=publicMinecraftListing({id:3,...fixture,secret:undefined});assert.equal(row.payload,undefined);assert.deepEqual(publicItemMetadata(row),{nativeMetadata:true,goodsFamily:'dunerealms',displayName:'Companion memorial bone',quality:'legendary',equipmentMark:14,season:'S1'});const view=itemLoreModel(publicItemMetadata(row));assert.equal(view.title,'Companion memorial bone');assert.equal(view.markLabel,'MK XIV');assert.equal(view.qualityLabel,'Legendary');assert.deepEqual(view.lore,[]);assert.equal(view.nativeMetadata,true);assert(!JSON.stringify(row).includes('PublicBukkitValues'));});
test('mismatched, truncated and oversized compressed payloads fail closed for presentation',()=>{assert.deepEqual(minecraftItemMetadata(fixture.payload,'DIAMOND'),{});assert.deepEqual(minecraftItemMetadata(fixture.payload.slice(0,-8),'BONE'),{});assert.throws(()=>decodeMinecraftPayload(gzipSync(Buffer.alloc(131073)).toString('base64')));assert.throws(()=>decodeMinecraftPayload('x'.repeat(65537)));});
test('text is plain data and public whitelist cannot carry authority or arbitrary artwork',()=>{assert.equal(minecraftText({text:'§6Bone',extra:[{text:' name'}],clickEvent:{value:'unsafe'}}),'Bone name');const out=publicItemMetadata({payload:fixture.payload,quality:'legendary',equipmentMark:14,authority:'admin',image:'javascript:alert(1)',enchantments:{protection:6,evil:999},lore:['<script>']});assert.deepEqual(out,{quality:'legendary',equipmentMark:14,lore:['<script>'],enchantments:{protection:6}});});

test('organisation gear retains its public purple designation without exposing item revision or identity',()=>{const payload=itemPayload({'minecraft:custom_name':JSON.stringify({text:'Old faithful'}),'minecraft:custom_data':{PublicBukkitValues:{'dunerealms:quality':'uncommon','dunerealms:equipment_mark':'2','dunerealms:refit_organisation':JSON.stringify({kind:'clan',id:'11111111-1111-4111-8111-111111111111',tag:'UART'}),'dunerealms:refit_instance':'private-item-instance'}}}),metadata=minecraftItemMetadata(payload,'WOODEN_SHOVEL'),out=publicItemMetadata(metadata),view=itemLoreModel(out);assert.deepEqual(view.organisationGear,{kind:'clan',tag:'UART'});assert.equal(view.title,'Old faithful');assert.equal(view.markLabel,'MK II');assert(!JSON.stringify(out).includes('private-item-instance'));assert(!JSON.stringify(out).includes('11111111-1111'));assert.equal(publicItemMetadata({organisationGear:{kind:'clan',tag:'<script>'}}).organisationGear,undefined);});

test('native ecology item models select original website icons through both public boundaries',()=>{for(const [id,material]of [['jerboa_raw_meat','rabbit'],['jerboa_cooked_meat','cooked_rabbit'],['jerboa_hide','rabbit_hide'],['jerboa_stew','rabbit_stew'],['jerboa_water_vial','potion']]){const payload=itemPayload({'minecraft:item_model':'dunerealms:ecology/'+id},material),out=publicItemMetadata(minecraftItemMetadata(payload,material));assert.equal(out.image,'/assets/minecraft-items/'+id+'.png');assert.equal(itemLoreModel(out).icon,'https://www.dunerealms.com'+out.image);}});

test('Exchange uses Cookbook art for matching registered native goods',()=>{
 const id='caladan_buttered_lobster',image='/recipe-icons/'+id+'.png';
 const native={'dunerealms:regional_food':id,'executableitems:ei-id':id};
 const listing=(values,material='cooked_cod')=>publicMinecraftListing({id:42,material,payload:itemPayload({'minecraft:custom_data':{PublicBukkitValues:values}},material)});
 const row=listing(native);
 assert.equal(row.image,image);
 assert.equal(row.cookbookCategory,'seafood');
 assert.equal(publicItemMetadata(row).image,image);
 assert.equal(itemLoreModel(publicItemMetadata(row)).icon,'https://www.dunerealms.com'+image);
 assert.equal(listing({...native,'executableitems:ei-id':'other'}).image,undefined);
 assert.equal(listing(native,'cod').image,undefined);
 assert.equal(listing({}).image,undefined);
 assert.equal(publicItemMetadata({image:'/recipe-icons/../lobster.png'}).image,undefined);
});
