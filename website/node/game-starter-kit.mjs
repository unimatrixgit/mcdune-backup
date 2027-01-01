import {createHash} from 'node:crypto';
import {STAFF_OFFICE_ACCOUNT_ID} from './organisation-keys.mjs';
import {starterIdentity,starterKitSnapshot} from './starter-kit-native-design.mjs';
import {intactStarterSnapshot,verifiedStarterKitEvidence,createStarterKitEvents} from './starter-kit-events.mjs';
import {STARTER_KIT_POLICY,STARTER_REPAIR_PARTS} from '../control-panel/public/starter-kit-policy.mjs';
import {kitsetDeliveryItems,signKitsetDelivery,kitGrantReceipt} from './kitset-grants.mjs';
import {validUuid} from './game-link.mjs';
import {NATIVE_SERVERS} from './native-server-scope.mjs';
const hash=v=>createHash('sha256').update(JSON.stringify(v)).digest('hex');
const rawHash=v=>createHash('sha256').update(v).digest('hex');
const first=async(db,sql,args=[])=>(await db.query(sql,args))[0]||null;

/** Recorded equipment instructions, followed by actual native inventory evidence. */
export function createGameStarterKit(db,keys,settings,{clock=Date.now}={}){
 const producer={},events=createStarterKitEvents(db,keys,{clock,authorizeProducer:async a=>a===producer});
 async function context(store,uuid){
  const rows=await store.query("SELECT a.id,a.username,a.role,c.faction FROM site_accounts a JOIN site_game_links l ON l.user_id=a.id JOIN site_character_choices c ON c.user_id=a.id AND c.minecraft_uuid=l.minecraft_uuid WHERE LOWER(l.minecraft_uuid)=? AND a.password_hash NOT LIKE '!%' AND a.role NOT IN ('system_account','official_account','memorial')",[uuid]);
  const seasons=await store.query("SELECT season_id FROM jarvis_progression_seasons WHERE state='active' AND starts_at<=? AND ends_at>?",[clock(),clock()]);
  if(rows.length!==1||seasons.length!==1||seasons[0].season_id!=='S01')throw Object.assign(Error('Verified current House and active Personal season are required.'),{code:'STARTER_CONTEXT'});
  return {...rows[0],uuid,seasonId:seasons[0].season_id};
 }
 async function blueprint(faction,season){
  const snapshot=intactStarterSnapshot(starterKitSnapshot(faction)),kitsetId=starterIdentity(season+':blueprint:'+faction),raw=JSON.stringify(snapshot.kitset),fingerprint=rawHash(raw);
  const grant=await keys.issue({accountId:STAFF_OFFICE_ACCOUNT_ID,keyType:'kit-definition',scopeId:'kitset:'+kitsetId+':v2',authorize:async(tx,{keyId})=>{
   await tx.query('INSERT INTO jarvis_kitset_versions(key_id,kitset_id,revision,author_id,design_json,fingerprint,created_at) VALUES(?,?,?,?,?,?,?)',[keyId,kitsetId,2,STAFF_OFFICE_ACCOUNT_ID,raw,fingerprint,clock()]);
  }});
  const saved=await first(db,'SELECT v.*,k.revoked_at,k.key_type FROM jarvis_kitset_versions v JOIN organisation_keys k ON k.id=v.key_id WHERE v.key_id=?',[grant.id]);
  if(!saved||saved.key_type!=='kit-definition'||saved.revoked_at!==null||saved.fingerprint!==fingerprint)throw Error('Verified starter blueprint requires review.');
  return {snapshot,blueprintId:kitsetId,blueprintVersion:2,blueprintKeyId:grant.id};
 }
 async function action(requestId){
  const row=await first(db,'SELECT a.*,k.account_id issuer,k.scope_id,k.key_type,k.revoked_at FROM jarvis_game_organisation_actions a JOIN organisation_keys k ON k.id=a.key_id WHERE a.request_id=?',[requestId]);
  if(!row||row.issuer!==row.account_id||row.key_type!=='organisation-action'||row.scope_id!=='game:'+requestId||row.revoked_at!==null||!['starter-obtain','starter-parts','starter-repair'].includes(row.action_id)||!['prepared','recorded'].includes(row.state)||rawHash(row.result_json)!==row.input_hash)throw Error('Verified starter instruction is unavailable.');
  const saved=JSON.parse(row.result_json);if(saved.requestId!==requestId||saved.uuid!==row.minecraft_uuid||saved.accountId!==row.account_id||'starter-'+saved.operation!==row.action_id)throw Error('Verified starter instruction changed.');
  intactStarterSnapshot(saved.snapshot);return saved;
 }
 async function prepare(actor,input){
  const journal=input.access==='journal';
  if(!validUuid(input.uuid)||!validUuid(input.requestId)||!(journal?input.npcUuid===undefined:input.access===undefined&&validUuid(input.npcUuid))||!NATIVE_SERVERS.includes(input.server)||!['obtain','parts','repair'].includes(input.operation))throw TypeError('Choose a confirmed starter journal action.');
  const c=await context(db,input.uuid);if(c.id!==actor.id)throw Error('Current player identity changed.');
  let proof=await verifiedStarterKitEvidence(db,c.id,c.seasonId,{minecraftUuid:c.uuid});
  if(input.operation!=='obtain'&&!proof)throw Error('Verified acquisition of your original T0 kit is required.');
  if(proof&&proof.acquisition.snapshot.version!==2)throw Error('Verified original starter kit requires review before native repair.');
  const source=proof?{snapshot:proof.acquisition.snapshot,blueprintId:proof.acquisition.blueprintId,blueprintVersion:proof.acquisition.blueprintVersion}:await blueprint(c.faction,c.seasonId);
  const requestId=input.operation==='parts'?input.requestId:starterIdentity(c.seasonId+':'+c.id+':'+input.operation),instanceId=proof?.acquisition.kitInstanceId||requestId;
  let saved=await first(db,'SELECT request_id FROM jarvis_game_organisation_actions WHERE request_id=?',[requestId]);
  if(!saved){await keys.issue({accountId:c.id,keyType:'organisation-action',scopeId:'game:'+requestId,authorize:async(tx,{keyId})=>{
   const fresh=await context(tx,input.uuid);if(fresh.id!==c.id||fresh.faction!==c.faction||fresh.seasonId!==c.seasonId)throw Error('Current player identity changed.');
   if(input.operation!=='obtain'){const evidence=await verifiedStarterKitEvidence(tx,c.id,c.seasonId,{minecraftUuid:c.uuid});if(!evidence||evidence.acquisitionKeyId!==proof.acquisitionKeyId)throw Error('Verified original starter evidence changed.');}
   const result={requestId,accountId:c.id,uuid:c.uuid,seasonId:c.seasonId,faction:c.faction,operation:input.operation,instanceId,...source,acquisitionKeyId:proof?.acquisitionKeyId||null},raw=JSON.stringify(result);
   await tx.query('INSERT INTO jarvis_game_organisation_actions(request_id,key_id,account_id,minecraft_uuid,action_id,input_hash,result_json,state,expires_at,created_at) VALUES(?,?,?,?,?,?,?,?,?,?)',[requestId,keyId,c.id,c.uuid,'starter-'+input.operation,rawHash(raw),raw,'prepared',0,clock()]);
  }});}
  saved=await action(requestId);if(saved.accountId!==c.id||saved.uuid!==c.uuid||saved.faction!==c.faction||saved.operation!==input.operation)throw Error('Verified starter instruction belongs to another House or identity.');
  return {ok:true,allowed:true,action:'prepare_starter',playerUuid:c.uuid,server:input.server,...(journal?{access:'journal'}:{npcUuid:input.npcUuid}),expiresAt:clock()+30000,requestId,instanceId,operation:input.operation,blueprintId:saved.blueprintId,blueprintVersion:saved.blueprintVersion,remainingDurabilityBps:STARTER_KIT_POLICY.remainingDurabilityBps,items:kitsetDeliveryItems(saved.snapshot.kitset),parts:STARTER_REPAIR_PARTS.map(p=>({...p,quality:'uncommon',equipmentMark:1})),instructionHash:hash(saved)};
 }
 async function record(input){
  if(!validUuid(input.eventId)||!validUuid(input.uuid)||!NATIVE_SERVERS.includes(input.server)||!['starter_acquired','starter_repaired'].includes(input.kind)||!Number.isSafeInteger(input.occurredAt)||input.occurredAt<=0||input.occurredAt>clock()+30000)throw TypeError('Verified native starter receipt is required.');
  const saved=await action(input.eventId),c=await context(db,input.uuid),operation=input.kind==='starter_acquired'?'obtain':'repair';
  if(saved.uuid!==c.uuid||saved.accountId!==c.id||saved.faction!==c.faction||saved.operation!==operation||saved.seasonId!==c.seasonId)throw Error('Verified starter receipt does not match its instruction.');
  const payload={eventId:input.eventId,uuid:c.uuid,seasonId:c.seasonId,kind:operation==='obtain'?'acquired':'repaired',occurredAt:input.occurredAt,kitInstanceId:saved.instanceId,...(operation==='obtain'?{blueprintId:saved.blueprintId,blueprintVersion:saved.blueprintVersion,faction:saved.faction,snapshot:saved.snapshot,remainingDurabilityBps:STARTER_KIT_POLICY.remainingDurabilityBps}:{acquisitionKeyId:saved.acquisitionKeyId,parts:STARTER_REPAIR_PARTS.map(p=>({id:p.id,quantity:p.quantity})),damagedKitSurrendered:true})};
  const result=await events.record(producer,payload);await db.query("UPDATE jarvis_game_organisation_actions SET state='recorded' WHERE request_id=? AND state='prepared'",[input.eventId]);return{ok:true,eventId:input.eventId,...result};
 }
 async function pendingRepairs(uuid,server){
  let c;try{c=await context(db,uuid);}catch(e){if(e.code==='STARTER_CONTEXT')return[];throw e;}const proof=await verifiedStarterKitEvidence(db,c.id,c.seasonId,{minecraftUuid:uuid});if(!proof?.repair||proof.acquisition.snapshot.version!==2)return[];
  const rows=await db.query("SELECT j.*,s.definition_id,k.account_id key_account,k.key_type,k.scope_id,k.revoked_at,k.used_at,c.account_id claim_account,c.reward_json claim_reward FROM jarvis_quest_reward_jobs j JOIN jarvis_quest_states s ON s.key_id=j.key_id JOIN jarvis_quest_claims c ON c.key_id=j.key_id JOIN organisation_keys k ON k.id=j.key_id WHERE j.account_id=? AND j.state IN ('queued','delivery_queued') AND s.definition_id=?",[c.id,STARTER_KIT_POLICY.repairDefinitionId]);
  const grants=[];for(const row of rows){
   if(row.claim_account!==c.id||row.key_account!==c.id||row.key_type!=='quest'||row.scope_id!==c.seasonId+':'+STARTER_KIT_POLICY.repairDefinitionId||row.revoked_at!==null||row.used_at==null)continue;
   const reward=JSON.parse(row.payload_json);if(reward.kind!=='starter-kit-replacement'||reward.policyVersion!==STARTER_KIT_POLICY.version||reward.quantity!==1||JSON.stringify(reward)!==JSON.stringify(JSON.parse(row.claim_reward)))continue;
   const kit=proof.acquisition.snapshot.kitset,raw=JSON.stringify(kit),requestId=row.key_id;
   grants.push(signKitsetDelivery({key_id:row.key_id,revision:2,fingerprint:rawHash(raw)},kit,{actorId:STAFF_OFFICE_ACCOUNT_ID,kitsetId:proof.acquisition.blueprintId,requestId,serverKey:server,linked:[{uuid,accountId:c.id,receiptId:kitGrantReceipt(requestId,uuid)}]},settings,clock()).envelope);
  }return grants;
 }
 async function acknowledgeRepairs(uuid,server,receipts){
  const done=new Set(receipts);for(const envelope of await pendingRepairs(uuid,server)){
   const payload=JSON.parse(Buffer.from(envelope.payload,'base64').toString());if(!done.has(payload.recipients[0].receiptId))continue;
   await db.query("UPDATE jarvis_quest_reward_jobs SET state='delivered' WHERE key_id=? AND account_id=? AND state IN ('queued','delivery_queued')",[payload.requestId,payload.recipients[0].accountId]);
  }
 }
 return {prepare,record,pendingRepairs,acknowledgeRepairs};
}
