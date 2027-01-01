import {createPOLProgression} from './progression-pol.mjs';
import {createSystemCharacters} from './system-characters.mjs';
import {STAFF_OFFICE_ACCOUNT_ID} from './organisation-keys.mjs';
import {imperialRaidInputHash,imperialRaidEventHash} from './imperial-raid-protocol.mjs';

const parse=JSON.parse;
export const isImperialRaidQuest=id=>/^RAID-[a-f0-9]{8}(?:-[a-f0-9]{4}){3}-[a-f0-9]{12}$/.test(id||'');
const definition=r=>({id:'RAID-'+r.id,season:r.season_id,branch:'clan',title:'Summon a Rival Raid',objective:'Complete this paid Imperial raid: 1,000 Reputation XP if the commander survives; 100 if defeated.',issuer:'gurney_halleck',issuerName:'Gurney Halleck',metric:'pol-raid-'+r.id,target:1,requires:[],requiresAny:[],verifiedOnly:true,optional:false,revision:1,xp:1000,imperialRaid:true});

// Rewards remain ordinary POL quest keys/claims/XP ledger entries. Only a
// receipt-bound terminal order can supply this adapter's completion evidence.
export function createImperialRaidQuests(central,keys,{clock=Date.now}={}){
 const observer=Object.freeze({source:'imperial-raid-receipts'});
 async function actorFor(id,store=central){return (await store.query("SELECT id,username,display_name,role FROM site_accounts WHERE id=? AND password_hash NOT LIKE '!%'",[id]))[0]||null;}
 async function verified(actor,store=central,{lock=false}={}){
  const raw=store.sourceStore||store;
  const links=await raw.query('SELECT minecraft_uuid FROM site_game_links WHERE user_id=?'+(lock?' FOR UPDATE':''),[actor.id]);
  if(links.length!==1)throw Error('Current raid quest identity required');
  const rows=await raw.query("SELECT * FROM jarvis_imperial_raid_orders WHERE actor_id=? AND accepted_json IS NOT NULL ORDER BY created_at,id"+(lock?' FOR UPDATE':''),[actor.id]);
  const verified=[];
  for(const row of rows){
   const intent=parse(row.intent_json),order=parse(row.accepted_json);
   const key=(await raw.query('SELECT account_id,key_type,scope_id,revoked_at FROM organisation_keys WHERE id=?',[order.receiptKeyId]))[0];
   if(!row.season_id||intent.uuid!==String(links[0].minecraft_uuid).toLowerCase()||row.minecraft_uuid!==intent.uuid||order.actorUuid!==intent.uuid||order.id!==row.id||order.requestId!==row.id||order.bankOrderId!==row.id||row.input_hash!==imperialRaidInputHash(intent)||order.inputHash!==row.input_hash||order.feeMinor!==String(2500000+500000*order.retaliationLevel)||![0,1,2,3].includes(order.retaliationLevel)||key?.account_id!==STAFF_OFFICE_ACCOUNT_ID||key.key_type!=='entity-state'||key.scope_id!=='state:imperial-raid:'+row.id||key.revoked_at!==null)throw Error('The original paid raid quest receipt requires reconciliation');
   const season=(await raw.query('SELECT starts_at,ends_at FROM jarvis_pol_progression_seasons WHERE season_id=?',[row.season_id]))[0];
   if(!season||order.acceptedAt<Number(season.starts_at)||order.acceptedAt>=Number(season.ends_at))throw Error('Original raid Reputation season required');
   let xp=null,eventId=null;
   if(['completed','failed'].includes(row.state)){
    const terminal=parse(row.outcome_json),event=(await raw.query('SELECT event_hash,response_json FROM jarvis_imperial_raid_events WHERE event_id=? AND order_id=?',[row.terminal_event_id,row.id]))[0],response=event&&parse(event.response_json);
    if(!event||event.event_hash!==imperialRaidEventHash(terminal)||terminal.eventId!==row.terminal_event_id||terminal.orderId!==row.id||response.orderId!==row.id||response.eventId!==terminal.eventId||response.state!==row.state||row.started_at===null||terminal.startedAt!==Number(row.started_at)||row.state==='completed'&&(terminal.outcome!=='survived'||terminal.activeMillis!==900000)||row.state==='failed'&&terminal.outcome!=='commander_defeated')throw Error('Verified terminal raid proof required');
    xp=row.state==='completed'?1000:100;eventId=terminal.eventId;
   }
   verified.push({...row,xp,eventId,definition:definition(row)});
  }
  return verified;
 }
 async function engineFor(actor){
  const records=await verified(actor),definitions=records.map(r=>r.definition);
  const engine=createPOLProgression(central,keys,{clock,definitions,
   authorizePlayer:async(a,store)=>!!await actorFor(a.id,store),resolvePlayer:actorFor,verifyAcquisition:async()=>false,
   authorizeIssuer:async(tx,d)=>{const identity=await createSystemCharacters(tx.sourceStore||tx,keys,{authorizeOperator:async()=>false}).inspect(d.issuer);if(!identity?.capabilities.includes('quest.issue'))throw Error('Verified raid quest issuer unavailable');return identity;},
   authorizeObservation:async(a,input,store)=>a===observer&&(await verified({id:input.accountId},store,{lock:true})).some(r=>r.definition.metric===input.metric&&r.season_id===input.seasonId&&r.xp!==null&&input.eventId==='raid-terminal:'+r.eventId&&input.value===1),
   authorizeClaim:async(a,d,store)=>(await verified(a,store,{lock:true})).some(r=>r.definition.id===d.id&&r.xp!==null),
   resolveAward:async(a,d,store)=>{const r=(await verified(a,store,{lock:true})).find(r=>r.definition.id===d.id);if(r?.xp===null||!r)throw Error('Raid outcome is not rewardable');return {xp:r.xp,reward:{},basis:{orderId:r.id,eventId:r.eventId,outcome:r.state,reputationOnly:true}};}
  });return {engine,records};
 }
 async function collect(actor){
  const {engine,records}=await engineFor(actor);
  const seasons=await central.query("SELECT season_id FROM jarvis_pol_progression_seasons WHERE state='active' AND starts_at<=? AND ends_at>?",[clock(),clock()]);
  if(seasons.length!==1)throw Error('Current Reputation season required');
  for(const r of records)if(r.xp!==null&&r.season_id===seasons[0].season_id)await engine.observe(observer,{accountId:actor.id,seasonId:r.season_id,metric:r.definition.metric,value:1,eventId:'raid-terminal:'+r.eventId,source:'paid-raid-terminal'});
  return {engine,records};
 }
 return Object.freeze({
  collect,
  async list(actor){const {engine,records}=await collect(actor);if(!records.length)return {state:'active',quests:[]};const view=await engine.list(actor);return {...view,quests:view.quests.map(q=>{const r=records.find(r=>r.definition.id===q.id);return {...q,xp:r.xp??1000,baseXP:r.xp??1000,rewardPolicy:{success:1000,defeat:100,xpType:'pol',personalXP:0,currency:0},canStart:q.canStart&&!['neutral'].includes(r.state),canClaim:q.canClaim&&r.xp!==null};})};},
  async start(actor,input){if(!isImperialRaidQuest(input.definitionId))throw Error('Unknown Imperial raid quest');const {engine,records}=await engineFor(actor);if(records.find(r=>r.definition.id===input.definitionId)?.state==='neutral')throw Error('Neutral raids do not award a quest');return engine.start(actor,input);},
  async claim(actor,input){const {engine}=await collect(actor);return engine.claim(actor,input);},
  async complete(_job,payload){
   const actor=await actorFor(payload.actorId);if(!actor)throw Error('Original raid actor unavailable');
   const {records}=await engineFor(actor),r=records.find(r=>r.id===payload.orderId);
   if(!r||r.eventId!==payload.eventId||r.xp!==payload.xp||parse(r.outcome_json).outcome!==payload.outcome)throw Error('Original raid quest job binding required');
   await this.claim(actor,{definitionId:r.definition.id,revision:1,requestId:r.eventId});return {done:true,orderId:r.id,xp:r.xp,xpType:'pol'};
  }
 });
}
