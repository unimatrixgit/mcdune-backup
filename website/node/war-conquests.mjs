import {createHash} from 'node:crypto';
import {STAFF_OFFICE_ACCOUNT_ID} from './organisation-keys.mjs';
import {setEntityParent} from './entity-relations.mjs';
const ACTION='war.conquest-settlement';
const first=(db,sql,args=[])=>db.first?db.first(sql,args):db.prepare(sql).bind(...args).first();
const hash=value=>createHash('sha256').update(JSON.stringify(value)).digest('hex');
const uuid=v=>typeof v==='string'&&/^[a-f0-9]{8}(?:-[a-f0-9]{4}){3}-[a-f0-9]{12}$/i.test(v);
const fail=message=>{throw Object.assign(Error(message),{status:409});};
const stableId=(id,label)=>{const h=hash([id,label]);return h.slice(0,8)+'-'+h.slice(8,12)+'-4'+h.slice(13,16)+'-a'+h.slice(17,20)+'-'+h.slice(20,32);};

// Existing system parent-link key issuance/consumption owns every domain write.
// The bank-side outbox only carries the immutable campaign ID, never a command.
export function createClanWarConquests(db,keys,{readWinningCampaign,verifySnapshot,settlePolitical=null,clock=Date.now}={}){
 if(!keys||typeof readWinningCampaign!=='function'||typeof verifySnapshot!=='function')throw TypeError('Verified campaign and current deed adapters are required.');
 const load=(store,request)=>first(store,'SELECT * FROM jarvis_generated_instructions WHERE request_id=? AND action_id=?',[request,ACTION]);
 return async campaignId=>{
  if(!uuid(campaignId))fail('Invalid campaign reference.');
  const campaign=await readWinningCampaign(campaignId);
  const political=campaign&&['world','universal','religious'].includes(campaign.mode);
  if(!campaign||campaign.id!==campaignId||!campaign.winnerSideId||!campaign.teams.some(t=>t.id===campaign.winnerSideId)||!campaign.provinces.length||!campaign.captures.length||campaign.captures.at(-1).sideId!==campaign.winnerSideId||!campaign.provinces.every(p=>p.ownerSideId===campaign.winnerSideId)||(!political&&(campaign.mode!=='clan'||campaign.teams.length!==2||campaign.teams.some(t=>t.party?.kind!=='clan'||t.party.id!==t.id)))||(political&&(typeof settlePolitical!=='function'||campaign.teams.some(t=>t.party?.kind!=='politics'))))fail('A verified completed campaign is required.');
  const requestId=stableId(campaignId,'conquest'),scopeId='war-conquest:'+campaignId,sourceHash=hash(campaign),fields={campaignId,winnerId:campaign.winnerSideId,sourceHash},encoded=JSON.stringify(fields);
  const existing=await load(db,requestId);
  if(existing){if(existing.fields_json!==encoded)fail('The recorded conquest source changed.');if(existing.state==='applied')return {keyId:existing.key_id,state:'applied',replayed:true,...JSON.parse(existing.manifest_json).receipt};}
  async function verify(tx){
   if(hash(await readWinningCampaign(campaignId))!==sourceHash)fail('The winning campaign changed.');
   const authority=await verifySnapshot(tx,campaign),losers=campaign.teams.filter(t=>t.id!==campaign.winnerSideId).map(t=>t.id).sort();
   if(!authority||authority.winnerId!==campaign.winnerSideId||!uuid(authority.winnerOwnerId)||JSON.stringify([...(authority.loserIds||[])].sort())!==JSON.stringify(losers))fail('Current conquest deeds require review.');
   return authority;
  }
  const grant=await keys.issue({accountId:STAFF_OFFICE_ACCOUNT_ID,keyType:'staff-parent-link',scopeId,authorize:async(tx,{keyId})=>{
   const prior=await load(tx,requestId);
   if(prior){if(prior.fields_json!==encoded)fail('Conquest reference conflict.');if(prior.state==='applied')return;await verify(tx);return;}
   const authority=await verify(tx);
   await tx.query("INSERT INTO jarvis_generated_instructions VALUES(?,?,?,?,1,?,?,'issued',?)",[keyId,requestId,STAFF_OFFICE_ACCOUNT_ID,ACTION,encoded,JSON.stringify({schema:1,source:fields,authority}),clock()]);
  }});
  const current=await load(db,requestId);if(!current||current.key_id!==grant.id||current.fields_json!==encoded)fail('The system conquest instrument requires review.');
  if(current.state==='applied')return {keyId:grant.id,state:'applied',replayed:true,...JSON.parse(current.manifest_json).receipt};
  const available=(await keys.list(STAFF_OFFICE_ACCOUNT_ID)).find(k=>k.id===grant.id&&k.status==='available');if(!available?.code)fail('The system conquest key is unavailable.');
  await keys.consume({accountId:STAFF_OFFICE_ACCOUNT_ID,keyType:'staff-parent-link',code:available.code,targetId:campaign.winnerSideId,requestId,apply:async(tx,{keyId,scopeId:scope})=>{
   const locked=await load(tx,requestId);if(scope!==scopeId||locked?.key_id!==keyId||locked.state!=='issued'||locked.fields_json!==encoded)fail('The conquest instrument changed.');
   const authority=await verify(tx);
   const result=political?await settlePolitical(tx,{campaign,authority,keyId,requestId,now:clock()}):null;
   if(!political)for(const loser of authority.loserIds)await setEntityParent(tx,{childKind:'clan',childId:loser,parentKind:'clan',parentId:authority.winnerId,origin:'conquest',keyId,requestId:stableId(campaignId,'parent:'+loser),actorId:authority.winnerOwnerId,now:clock()});
   const receipt={winnerId:authority.winnerId,loserIds:authority.loserIds,...result,settledAt:clock(),sourceHash};
   await tx.query("UPDATE jarvis_generated_instructions SET state='applied',manifest_json=? WHERE key_id=?",[JSON.stringify({...JSON.parse(locked.manifest_json),receipt}),keyId]);
  }});
  const done=await load(db,requestId);if(done?.state!=='applied')fail('Conquest settlement remains pending.');
  return {keyId:grant.id,state:'applied',replayed:false,...JSON.parse(done.manifest_json).receipt};
 };
}
