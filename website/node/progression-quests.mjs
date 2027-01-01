import {questChannel} from '../control-panel/public/cp-v2/cp-v2-quest-channels.mjs';
import {createHash,randomUUID} from 'node:crypto';
import {QUEST_DEFINITIONS,questPrerequisites,questAwardXP,xpAtLevel,acquisitionMetric} from './progression-definitions.mjs';
import {creditXP} from './progression-xp-ledger.mjs';
import {lockXPAccount,readActiveXPSeason,saveXPAccount} from './progression-xp-store.mjs';
import {cooldownState} from '../control-panel/public/action-cooldown-policy.mjs';
const uuid=v=>typeof v==='string'&&/^[a-f0-9]{8}(?:-[a-f0-9]{4}){3}-[a-f0-9]{12}$/i.test(v);
const digest=value=>createHash('sha256').update(JSON.stringify(value)).digest('hex');
const cap=season=>Number(season.level_cap)===0?Number.MAX_SAFE_INTEGER:xpAtLevel(Number(season.level_cap),Number(season.curve_base));
const read=async(db,sql,args=[])=>{const rows=await db.query(sql,args);return rows[0]||null;};
const deterministicId=text=>{const h=createHash('sha256').update(text).digest('hex');return h.slice(0,8)+'-'+h.slice(8,12)+'-5'+h.slice(13,16)+'-8'+h.slice(17,20)+'-'+h.slice(20,32);};
export function createQuestProgression(db,keys,{definitions=QUEST_DEFINITIONS,authorizePlayer,authorizeObservation,verifyAcquisition,resolvePlayer,authorizeClaim=async()=>true,resolveAward=async(_actor,_d,_tx,award)=>award,clock=Date.now}){
 if(![authorizePlayer,authorizeObservation,verifyAcquisition,resolvePlayer].every(f=>typeof f==='function'))throw TypeError('Verified quest adapters required');
 const ids=definitions.map(d=>d.id),placeholders=ids.map(()=>'?').join(',');
 const types=new Map(definitions.map(d=>[d.id,d])),metrics=new Set(definitions.map(d=>d.metric));
 if(types.size!==definitions.length)throw TypeError('Duplicate quest definitions');
 const definition=id=>{const d=types.get(id);if(!d)throw Error('Unknown quest definition');return d;};
 const successors=d=>definitions.filter(next=>next.season===d.season&&next.branch===d.branch&&((next.requires||[]).includes(d.id)||(next.requiresAny||[]).includes(d.id)));
 const nextPurpose=id=>'quest-next:'+digest([id]).slice(0,21);
 // This runs after reward commit: issuing another key must never nest a key transaction.
 async function processNextQuests({accountId=null,parentId=null,actor=null}={}){
  if(accountId!==null&&!uuid(accountId))throw TypeError('Invalid completion account');
  const args=[],where=[parentId?'purpose=?':"purpose LIKE 'quest-next:%'"];
  if(parentId)args.push(nextPurpose(parentId));if(accountId){where.push('account_id=?');args.push(accountId);}
  const scope=where.join(' AND '),select="SELECT * FROM jarvis_progression_outbox WHERE state='queued' AND "+scope+' ORDER BY created_at,id LIMIT 20';
  let jobs=await db.query(select,args);
  // Drain each bounded wave before retrying blocked predecessors, so an old
  // batch cannot starve later players. Keep the original creation timestamps.
  if(!jobs.length){await db.query("UPDATE jarvis_progression_outbox SET state='queued' WHERE state='deferred' AND "+scope,args);jobs=await db.query(select,args);}
  const result={started:0,failed:0,pending:false,nextQuestId:null,choices:[]};
  for(const job of jobs)try{
   const current=actor?.id===job.account_id?actor:await resolvePlayer(job.account_id);if(!current)throw Error('Player unavailable');
   const parent=definition(JSON.parse(job.payload_json).definitionId),view=await service.list(current);
   if(parent.season!==job.season_id||view.season?.id!==job.season_id){await db.query("UPDATE jarvis_progression_outbox SET state='completed' WHERE id=? AND state='queued'",[job.id]);continue;}
   const done=new Set(view.quests.filter(q=>q.state==='claimed').map(q=>q.id));if(!done.has(parent.id))throw Error('Quest predecessor is not claimed');
   const children=successors(parent).filter(d=>!done.has(d.id)),existing=children.map(d=>view.quests.find(q=>q.id===d.id)).filter(q=>q?.keyId);
   let finish=false;
   if(existing.length){result.nextQuestId=existing.length===1?existing[0].id:null;result.choices=existing.length>1?existing.map(q=>q.id):[];finish=true;}
   else{
    const eligible=children.filter(d=>questPrerequisites(d,done)&&view.quests.find(q=>q.id===d.id)?.canStart);
    if(eligible.length===1){const next=eligible[0],key=await service.start(current,{definitionId:next.id});result.started+=key.created?1:0;result.nextQuestId=next.id;finish=true;}
    else if(eligible.length>1){result.choices=eligible.map(d=>d.id);finish=true;}
    else if(!children.length)finish=true;
    else result.pending=true;
   }
   await db.query("UPDATE jarvis_progression_outbox SET state=? WHERE id=? AND state='queued'",[finish?'completed':'deferred',job.id]);
  }catch{result.failed++;result.pending=true;await db.query("UPDATE jarvis_progression_outbox SET state='deferred' WHERE id=? AND state='queued'",[job.id]);}
  return result;
 }
 async function player(actor,store=db){if(!uuid(actor?.id)||!await authorizePlayer(actor,store))throw Error('Current player identity required');}
 async function claimed(store,id,season){return new Set((await store.query('SELECT s.definition_id FROM jarvis_quest_states s JOIN jarvis_quest_claims c ON c.key_id=s.key_id WHERE s.account_id=? AND s.season_id=? AND s.definition_id IN ('+placeholders+')',[id,season,...ids])).map(r=>r.definition_id));}
 async function questCooldown(store,accountId,d){
  if(!d.repeatable)return {available:true,cooldownUntil:null};
  if(!Number.isSafeInteger(d.cooldownMs)||d.cooldownMs<=0||typeof d.cooldownGroup!=='string'||!/^[A-Za-z0-9-]+$/.test(d.cooldownGroup))throw Error('Repeatable quest cooldown is not configured');
  // A stable family prefix survives episode and season changes. The XP account
  // lock in start/claim serializes concurrent rewards for this player.
  const prior=await read(store,'SELECT MAX(c.claimed_at) last_claimed_at FROM jarvis_quest_claims c JOIN jarvis_quest_states s ON s.key_id=c.key_id WHERE c.account_id=? AND s.definition_id LIKE ?',[accountId,d.cooldownGroup+'-'+accountId.toLowerCase()+'-%']);
  return cooldownState(prior?.last_claimed_at==null?null:Number(prior.last_claimed_at),d.cooldownMs,clock());
 }
 async function eligibility(store,id,d,season,state){
  const completed=await claimed(store,id,season.season_id),fact=await read(store,'SELECT quantity FROM jarvis_progression_facts WHERE account_id=? AND season_id=? AND metric=?',[id,season.season_id,d.metric]);
  const bypass=!d.optional&&!d.verifiedOnly&&state.effectiveXP>=cap(season),prerequisites=questPrerequisites(d,completed);
  return {progress:Number(fact?.quantity||0),ready:bypass||prerequisites&&Number(fact?.quantity||0)>=d.target,prerequisites:bypass||prerequisites,reason:bypass?'xp-threshold':'verified-objective'};
 }
 async function updateFact(tx,{accountId,season,metric,value}){
  const old=await tx.first('SELECT quantity FROM jarvis_progression_facts WHERE account_id=? AND season_id=? AND metric=? FOR UPDATE',[accountId,season.season_id,metric]);
  const quantity=Math.max(Number(old?.quantity||0),value);
  await tx.query('INSERT INTO jarvis_progression_facts(account_id,season_id,metric,quantity,updated_at) VALUES(?,?,?,?,?) ON DUPLICATE KEY UPDATE quantity=VALUES(quantity),updated_at=VALUES(updated_at)',[accountId,season.season_id,metric,quantity,clock()]);
  const states=await tx.query("SELECT definition_id,key_id FROM jarvis_quest_states WHERE account_id=? AND season_id=? AND state='active' FOR UPDATE",[accountId,season.season_id]);
  for(const row of states){const d=types.get(row.definition_id);if(!d||d.metric!==metric)continue;const profile=await lockXPAccount(tx,accountId,clock()),eligible=await eligibility(tx,accountId,d,season,profile);
   await tx.query('UPDATE jarvis_quest_states SET progress_value=?,state=?,completed_at=? WHERE key_id=?',[Math.min(quantity,d.target),eligible.ready?'completed':'active',eligible.ready?clock():null,row.key_id]);
  }
  return quantity;
 }
 const service={
  async list(actor){
   await player(actor);const now=clock(),seasons=await db.query("SELECT * FROM jarvis_progression_seasons WHERE state='active' AND starts_at<=? AND ends_at>?",[now,now]);
   if(!seasons.length)return {state:'season-not-configured',quests:[]};if(seasons.length!==1)throw Error('Season configuration is ambiguous');
   const season=seasons[0],row=await read(db,'SELECT * FROM jarvis_progression_accounts WHERE account_id=?',[actor.id]),profile={totalXP:Number(row?.total_xp||0),effectiveXP:Number(row?.effective_xp||0),reserveXP:Number(row?.total_xp||0)-Number(row?.effective_xp||0),level:Number(row?.level_no||1)};
   const states=await db.query('SELECT * FROM jarvis_quest_states WHERE account_id=? AND season_id=? AND definition_id IN ('+placeholders+')',[actor.id,season.season_id,...ids]),configs=await db.query('SELECT * FROM jarvis_quest_config WHERE definition_id IN ('+placeholders+')',ids),done=await claimed(db,actor.id,season.season_id),quests=[];
   const facts=new Map((await db.query('SELECT metric,quantity FROM jarvis_progression_facts WHERE account_id=? AND season_id=?',[actor.id,season.season_id])).map(f=>[f.metric,Number(f.quantity)]));
   for(const d of definitions.filter(d=>d.season===season.season_id)){const state=states.find(s=>s.definition_id===d.id),config=configs.find(c=>c.definition_id===d.id),progress=facts.get(d.metric)||0,bypass=!d.optional&&!d.verifiedOnly&&profile.effectiveXP>=cap(season),prerequisites=bypass||questPrerequisites(d,done),eligible={progress,prerequisites,ready:bypass||prerequisites&&progress>=d.target},configured=Number.isSafeInteger(config?.xp)&&config.xp>=0;
    const cooldown=await questCooldown(db,actor.id,d);
    quests.push({id:d.id,title:d.title,objective:d.objective||null,issuer:d.issuer||null,issuerName:d.issuerName||null,branch:d.branch,metric:d.metric,executionRequirements:d.executionRequirements||null,channel:questChannel(d.executionRequirements),requires:d.requires,optional:!!d.optional,target:d.target,progress:Math.min(eligible.progress,d.target),state:done.has(d.id)?'claimed':eligible.ready?'completed':state?.state||'not-started',keyId:state?.key_id||null,canStart:eligible.prerequisites&&!done.has(d.id)&&cooldown.available,canClaim:eligible.ready&&configured&&!done.has(d.id)&&cooldown.available,cooldownUntil:cooldown.cooldownUntil,cooldownMs:d.cooldownMs||null,revision:config?Number(config.revision):null,xp:configured?questAwardXP(d,config.xp):null,rewardConfigured:configured});
   }
   return {state:'active',season:{id:season.season_id,startsAt:Number(season.starts_at),endsAt:Number(season.ends_at),curveBase:Number(season.curve_base),levelCap:Number(season.level_cap)===0?null:Number(season.level_cap)},profile,quests};
  },
  async start(actor,{definitionId}){
   const d=definition(definitionId);await player(actor);
   return keys.issue({accountId:actor.id,keyType:'quest',scopeId:d.season+':'+d.id,authorize:async(tx,{keyId})=>{
    await player(actor,tx);const state=await lockXPAccount(tx,actor.id,clock()),season=await readActiveXPSeason(tx,clock(),d.season),prior=await tx.first('SELECT key_id FROM jarvis_quest_states WHERE account_id=? AND definition_id=? AND season_id=? FOR UPDATE',[actor.id,d.id,season.season_id]);if(prior)return;
    const e=await eligibility(tx,actor.id,d,season,state);if(!e.prerequisites)throw Error('Quest prerequisites are not completed');
    if(!(await questCooldown(tx,actor.id,d)).available)throw Error('Repeatable quest cooldown is active');
    await tx.query('INSERT INTO jarvis_quest_states(key_id,account_id,definition_id,season_id,state,progress_value,revision,started_at,completed_at) VALUES(?,?,?,?,?,?,?,?,?)',[keyId,actor.id,d.id,season.season_id,e.ready?'completed':'active',Math.min(e.progress,d.target),d.revision,clock(),e.ready?clock():null]);
   }});
  },
  async observe(actor,input){
   const {accountId,seasonId,metric,value,eventId,source}=input||{};
   if(!uuid(accountId)||!metrics.has(metric)||metric.startsWith('acquired-')||!Number.isSafeInteger(value)||value<0||typeof eventId!=='string'||eventId.length<1||eventId.length>160||typeof source!=='string'||source.length<1||source.length>32)throw TypeError('Invalid verified quest observation');
   const fingerprint=digest([accountId,seasonId,metric,value,source]);
   return db.transaction(async tx=>{
    if(!await authorizeObservation(actor,input,tx))throw Error('Trusted observation authority required');
    await lockXPAccount(tx,accountId,clock());const season=await readActiveXPSeason(tx,clock(),seasonId),prior=await tx.first('SELECT fingerprint FROM jarvis_progression_observations WHERE event_id=? FOR UPDATE',[eventId]);
    if(prior){if(prior.fingerprint!==fingerprint)throw Error('Observation reference conflict');return {replayed:true};}
    await tx.query('INSERT INTO jarvis_progression_observations(event_id,account_id,season_id,fingerprint,source,created_at) VALUES(?,?,?,?,?,?)',[eventId,accountId,season.season_id,fingerprint,source,clock()]);
    return {replayed:false,progress:await updateFact(tx,{accountId,season,metric,value})};
   });
  },
  async recordAcquisition(actor,{accountId,kind,entityId,origin,sourceKeyId=null}){
   const metric=acquisitionMetric(kind,origin);if(!uuid(accountId)||!uuid(entityId)||!metric)throw TypeError('Only confirmed acquisitions count');
   return db.transaction(async tx=>{
    if(!await verifyAcquisition(actor,{accountId,kind,entityId,origin,sourceKeyId},tx))throw Error('Verified deed settlement required');
    await lockXPAccount(tx,accountId,clock());const season=await readActiveXPSeason(tx,clock()),prior=await tx.first('SELECT origin FROM jarvis_progression_acquisitions WHERE account_id=? AND entity_kind=? AND entity_id=? FOR UPDATE',[accountId,kind,entityId]);
    if(prior)return {replayed:true};
    await tx.query('INSERT INTO jarvis_progression_acquisitions(account_id,entity_kind,entity_id,origin,created_at) VALUES(?,?,?,?,?)',[accountId,kind,entityId,origin,clock()]);
    const count=await tx.first('SELECT COUNT(*) total FROM jarvis_progression_acquisitions WHERE account_id=? AND entity_kind=?',[accountId,kind]);return {replayed:false,progress:await updateFact(tx,{accountId,season,metric,value:Number(count.total)})};
   });
  },
  async claim(actor,{definitionId,requestId,revision}){
   if(!uuid(requestId)||!Number.isSafeInteger(revision)||revision<1)throw TypeError('Review the current quest reward');
   await player(actor);const d=definition(definitionId),grant=await service.start(actor,{definitionId}),prior=await read(db,'SELECT request_id,account_id FROM jarvis_quest_claims WHERE key_id=?',[grant.id]);
   if(prior){if(prior.account_id!==actor.id)throw Error('Quest claim unavailable');let autoNext;try{autoNext=await processNextQuests({accountId:actor.id,parentId:d.id,actor});}catch{autoNext={started:0,failed:1,pending:true,nextQuestId:null,choices:[]};}return {keyId:grant.id,replayed:true,autoNext,nextQuestId:autoNext.nextQuestId};}
   const key=(await keys.list(actor.id)).find(k=>k.id===grant.id);if(!key?.code)throw Error('Quest instrument is unavailable');
   const result=await keys.consume({accountId:actor.id,keyType:'quest',code:key.code,targetId:actor.id,requestId,apply:async(tx,{keyId,scopeId})=>{
    await player(actor,tx);const state=await lockXPAccount(tx,actor.id,clock()),season=await readActiveXPSeason(tx,clock(),d.season),e=await eligibility(tx,actor.id,d,season,state);
    if(!await authorizeClaim(actor,d,tx,{eligibility:e,season,state})||scopeId!==d.season+':'+d.id||!e.ready)throw Error('Quest objective is not complete');
    if(!(await questCooldown(tx,actor.id,d)).available)throw Error('Repeatable quest cooldown is active');
    const config=await tx.first('SELECT * FROM jarvis_quest_config WHERE definition_id=? FOR UPDATE',[d.id]);
    if(!config||!Number.isSafeInteger(config.xp)||config.xp<0||Number(config.revision)!==revision)throw Error('Quest reward changed or is not configured');
    const baseXP=questAwardXP(d,config.xp),baseReward=config.reward_json?JSON.parse(config.reward_json):{},award=await resolveAward(actor,d,tx,{xp:baseXP,reward:baseReward,keyId,revision,season}),{xp,reward}=award;
    if(!Number.isSafeInteger(xp)||xp<0||!reward||typeof reward!=='object'||Array.isArray(reward))throw Error('Invalid verified quest award');
    await tx.query('INSERT INTO jarvis_quest_claims(key_id,request_id,account_id,xp,reward_json,claimed_at) VALUES(?,?,?,?,?,?)',[keyId,requestId,actor.id,xp,JSON.stringify(reward),clock()]);
    await saveXPAccount(tx,actor.id,creditXP(state,xp,{capXP:cap(season)}),season,keyId,'quest-claimed',{definitionId:d.id,xp,reason:e.reason,...(award.basis?{awardBasis:award.basis}:{})},clock());
    await tx.query("UPDATE jarvis_quest_states SET state='claimed',completed_at=COALESCE(completed_at,?) WHERE key_id=?",[clock(),keyId]);
    if(Object.keys(reward).length)await tx.query("INSERT INTO jarvis_quest_reward_jobs(key_id,account_id,season_id,payload_json,state,created_at) VALUES(?,?,?,?,'queued',?)",[keyId,actor.id,season.season_id,JSON.stringify(reward),clock()]);
    if(successors(d).length)await tx.query("INSERT INTO jarvis_progression_outbox(id,account_id,season_id,purpose,payload_json,state,created_at) VALUES(?,?,?,?,?,'queued',?) ON DUPLICATE KEY UPDATE purpose=VALUES(purpose)",[deterministicId('quest-next:'+actor.id+':'+d.season+':'+d.id),actor.id,d.season,nextPurpose(d.id),JSON.stringify({definitionId:d.id}),clock()]);
   }});
   let autoNext;try{autoNext=await processNextQuests({accountId:actor.id,parentId:d.id,actor});}catch{autoNext={started:0,failed:1,pending:true,nextQuestId:null,choices:[]};}
   return {...result,autoNext,nextQuestId:autoNext.nextQuestId};
  },
  async completeMandatory(actor){
   await player(actor);const view=await service.list(actor);if(view.state!=='active')throw Error('No active quest season');
   const season=await read(db,'SELECT * FROM jarvis_progression_seasons WHERE season_id=?',[view.season.id]);if(view.profile.effectiveXP<cap(season))throw Error('XP completion threshold not reached');
   let completed=0;for(const quest of view.quests.filter(q=>!q.optional&&!types.get(q.id)?.verifiedOnly&&q.state!=='claimed')){
    if(!quest.rewardConfigured)throw Error('Mandatory reward configuration is incomplete');
    await service.claim(actor,{definitionId:quest.id,revision:quest.revision,requestId:deterministicId('automatic:'+actor.id+':'+season.season_id+':'+quest.id)});completed++;
   }
   return {completed};
  },
  async completeVerifiedBranch(actor,branch,{exclude=[]}={}){
   if(!Array.isArray(exclude)||exclude.some(id=>typeof id!=='string'||!definitions.some(d=>d.id===id&&d.branch===branch)))throw TypeError('Registered branch exclusions required');
   await player(actor);let completed=0;
   for(const d of definitions.filter(d=>d.branch===branch&&!d.repeatable&&!exclude.includes(d.id))){
    const view=await service.list(actor),q=view.quests.find(q=>q.id===d.id);if(!q||q.state==='claimed')continue;
    if(!q.canClaim||!q.rewardConfigured)throw Error('Verified branch completion is not ready');
    await service.claim(actor,{definitionId:q.id,revision:q.revision,requestId:deterministicId('branch:'+actor.id+':'+view.season.id+':'+q.id)});completed++;
   }return {completed};
  },
  /** Pays every quest whose verified objective is already met, including ones finished while offline.
   * Only real progress counts: the XP-cap bypass that marks unfinished mandatory quests as claimable never triggers this.
   * Request ids are derived from the player and quest, so a repeated sweep replays instead of paying twice. Repeatable quests stay manual. */
  async settleCompleted(actor,{maxPasses=6}={}){
   await player(actor);const settled=[];let failed=0;
   for(let pass=0;pass<maxPasses;pass++){
    const view=await service.list(actor);if(view.state!=='active')break;
    const due=view.quests.filter(q=>q.state==='completed'&&q.canClaim&&q.rewardConfigured&&Number.isSafeInteger(q.revision)&&q.target>0&&q.progress>=q.target&&!types.get(q.id)?.repeatable&&!settled.some(s=>s.id===q.id));
    if(!due.length)break;let paid=0;
    for(const q of due)try{
     await service.claim(actor,{definitionId:q.id,revision:q.revision,requestId:deterministicId('login:'+actor.id+':'+view.season.id+':'+q.id)});
     settled.push({id:q.id,title:q.title,xp:q.xp,branch:q.branch});paid++;
    }catch{failed++;}
    if(!paid)break;
   }
   return {settled,failed};
  },
  async processCompletions({accountId=null}={}){
   if(accountId!==null&&!uuid(accountId))throw TypeError('Invalid completion account');
   const jobs=await db.query("SELECT * FROM jarvis_progression_outbox WHERE purpose='mandatory-completion' AND state='queued'"+(accountId?' AND account_id=?':'')+' ORDER BY created_at,id LIMIT 20',accountId?[accountId]:[]);let completed=0,failed=0;
   for(const job of jobs)try{const actor=await resolvePlayer(job.account_id);if(!actor)throw Error('Player unavailable');const view=await service.list(actor);if(view.season?.id!==job.season_id)throw Error('Season is no longer active');await service.completeMandatory(actor);await db.query("UPDATE jarvis_progression_outbox SET state='completed' WHERE id=? AND state='queued'",[job.id]);completed++;}catch{failed++;}
   const next=await processNextQuests({accountId});failed+=next.failed;
   return {completed,failed};
  }
 };
 return Object.freeze(service);
}
