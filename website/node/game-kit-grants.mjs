import {gameAuthorized,validUuid,json} from './game-link.mjs';
import {pendingKitsetGrants} from './kitset-grants.mjs';
import {pendingItemGifts} from './item-gifts.mjs';
export function createGameKitGrantsAPI(db,settings,dependencies={}){return async request=>{
 if(!gameAuthorized(request,settings))return json({message:'Unauthorized'},401);
 const url=new URL(request.url);if(url.pathname!=='/internal/game/kit-grants'||url.search||request.method!=='POST')return json({message:'Not found'},404);
 try{
  const reader=request.body?.getReader();if(!reader)return json({message:'Game identity required.'},400);let raw='';
  try{let bytes=0;const parts=[];while(true){const {value,done}=await reader.read();if(done)break;bytes+=value.length;if(bytes>1024){await reader.cancel();return json({message:'Request too large'},413);}parts.push(value);}raw=Buffer.concat(parts).toString('utf8');}finally{reader.releaseLock();}
  const input=JSON.parse(raw);if(!input||Object.keys(input).some(k=>!['uuid','serverKey','itemGifts'].includes(k))||Object.hasOwn(input,'itemGifts')&&input.itemGifts!==true||!validUuid(input.uuid)||typeof input.serverKey!=='string'||!/^[-a-z0-9_]{1,48}$/.test(input.serverKey))return json({message:'Current game identity required.'},400);
  let grants=await (dependencies.pending||pendingKitsetGrants)(db,input.uuid,input.serverKey,settings);
  if(dependencies.starter)grants.push(...await dependencies.starter.pendingRepairs(input.uuid,input.serverKey));
  if(dependencies.pool&&input.itemGifts===true)grants.push(...await pendingItemGifts(db,input.uuid,input.serverKey,settings,dependencies.pool));
  if(dependencies.commerce){const actors=await db.query("SELECT a.id FROM site_accounts a JOIN site_game_links l ON l.user_id=a.id WHERE LOWER(l.minecraft_uuid)=? AND a.password_hash NOT LIKE '!%' AND a.role NOT IN ('system_account','official_account','memorial')",[input.uuid]);if(actors.length!==1)throw Error('Current linked buyer required');grants.push(...await dependencies.commerce.pending(actors[0].id,input.uuid,input.serverKey));}
  if(dependencies.pool&&grants.length){
   const ids=grants.map(g=>JSON.parse(Buffer.from(g.payload,'base64')).recipients[0].receiptId),args=[input.uuid,...ids];
   const completed=await dependencies.pool.query({text:"SELECT id FROM dune_exchange_inventory_ops WHERE actor_uuid=$1 AND kind='kit-grant' AND id IN ("+ids.map((_,i)=>'$'+(i+2)).join(',')+')',values:args,query_timeout:5000});
   const done=new Set(completed.rows.map(r=>r.id));if(dependencies.starter)await dependencies.starter.acknowledgeRepairs(input.uuid,input.serverKey,[...done]);grants=grants.filter((_,i)=>!done.has(ids[i]));
  }
  let bytes=0;grants=grants.filter(g=>{const size=Buffer.byteLength(JSON.stringify(g));if(bytes+size>750000)return false;bytes+=size;return true;}).slice(0,16);
  return json({ok:true,schema:1,playerUuid:input.uuid,grants});
 }catch{return json({message:'Kit gifts remain queued. Please retry.'},503);}
};}
