import test from 'node:test';
import assert from 'node:assert/strict';
import {serverKitPayload,serverKitRegister} from '../control-panel/public/cp-v2/cp-v2-kit-directorate.mjs';
import {validateStudioRequest} from '../control-panel/kit-studio.mjs';
const input={quality:'rare',name:'Imperial guard',color:'#345678',lore:'First line\nSecond line',price:'123.45',helmet:'Guard hood'};
const design={id:'d',quality:'rare',version:4},listing={version:7};
test('all V2 server-kit operations meet the existing production validator and preserve revisions',()=>{
 for(const action of ['save','save_publish','publish','unpublish','archive','restore']){
  const payload=serverKitPayload(action,input,design,listing);assert.deepEqual(validateStudioRequest(payload),payload,action);assert.equal(payload.kind,'server_sale');
  if(['save','save_publish','archive','restore'].includes(action))assert.equal(payload.version,4);
  if(['publish','unpublish','save_publish'].includes(action)){assert.equal(payload.priceCents,12345);assert.equal(payload.listingVersion,7);assert.equal(payload.shopType,'server');}
 }
});
test('new drafts start at zero and invalid or rounded prices cannot reach publication',()=>{
 assert.equal(serverKitPayload('save',input,null,null).version,0);
 for(const price of ['1.005','0','-1','1000000.01','1e3'])assert.throws(()=>serverKitPayload('save_publish',{...input,price},null,null));
 for(const bad of [{name:'x'},{color:'bad'},{lore:'a'.repeat(81)},{quality:'mythic'},{helmet:'<script>'}])assert.throws(()=>serverKitPayload('save',{...input,...bad},design,listing));
 assert.throws(()=>serverKitPayload('archive',input,null,null));
});
test('server workshop refuses personal-mode data and malformed rarity registers',()=>{
 const tiers=['common','uncommon','rare','very_rare','legendary'].map(quality=>({quality,unlocked:true}));const good={serverMode:true,tiers,designs:[],listings:[]};assert.equal(serverKitRegister(good),good);
 for(const bad of [{serverMode:false},{tiers:[]},{designs:[{quality:'rare',commerce_kind:'personal_sale'}]}])assert.throws(()=>serverKitRegister({...good,...bad}));
});
