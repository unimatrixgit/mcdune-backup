import {randomUUID,createHash} from 'node:crypto';
import {STAFF_OFFICE_ACCOUNT_ID} from './organisation-keys.mjs';
import {identity} from './auth.mjs';
import {createEventAuthority,eventInput} from './jarvis-events.mjs';
import {createRealmEventRecord} from './realm-event-records.mjs';
import {readWarCampaignReport,cancelPreparedWarCampaign,prepareWarCampaign} from './war-campaign-store.mjs';
import {PUBLIC_OFFICES} from './public-government.mjs';
import {WAR_COALITION_SCHEMA,readWarCoalitions,changeWarCoalition} from './war-coalitions.mjs';
import {imperialClientTargets,imperialDefender,imperialClientDecision} from './war-imperial-protection.mjs';
import {politicalWarParties} from './war-political-rosters.mjs';
import {WAR_BLOCK_MS,WAR_MODES,warPartyKey,agreedWarBlock} from '../control-panel/public/war-exchange-policy.mjs';
export const WAR_EXCHANGE_SCHEMA=[
 WAR_COALITION_SCHEMA,
 `CREATE TABLE IF NOT EXISTS jarvis_war_calendar_guard(id INTEGER PRIMARY KEY) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4`,
 `CREATE TABLE IF NOT EXISTS jarvis_war_proposals(id CHAR(36) PRIMARY KEY,request_id CHAR(36) NOT NULL UNIQUE,actor_id CHAR(36) NOT NULL,scope_kind VARCHAR(12) NOT NULL,scope_id VARCHAR(36) NOT NULL,mode VARCHAR(16) NOT NULL,title VARCHAR(100) NOT NULL,message TEXT NOT NULL,parties_json TEXT NOT NULL,state VARCHAR(16) NOT NULL,revision INTEGER NOT NULL,calendar_event_id CHAR(36) NULL,created_at BIGINT NOT NULL,updated_at BIGINT NOT NULL) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4`,
 `CREATE TABLE IF NOT EXISTS jarvis_war_slots(proposal_id CHAR(36) NOT NULL,party_key VARCHAR(50) NOT NULL,starts_at BIGINT NOT NULL,ends_at BIGINT NOT NULL,actor_id CHAR(36) NOT NULL,request_id CHAR(36) NOT NULL UNIQUE,created_at BIGINT NOT NULL,PRIMARY KEY(proposal_id,party_key)) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4`,
 `CREATE TABLE IF NOT EXISTS jarvis_war_rosters(proposal_id CHAR(36) NOT NULL,party_key VARCHAR(50) NOT NULL,selection_json TEXT NOT NULL,actor_id CHAR(36) NOT NULL,request_id CHAR(36) NOT NULL UNIQUE,updated_at BIGINT NOT NULL,PRIMARY KEY(proposal_id,party_key)) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4`,
 `CREATE TABLE IF NOT EXISTS jarvis_war_history(id CHAR(36) PRIMARY KEY,proposal_id CHAR(36) NOT NULL,actor_id CHAR(36) NOT NULL,action VARCHAR(20) NOT NULL,details TEXT NOT NULL,created_at BIGINT NOT NULL) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4`
];
const uuid=v=>typeof v==='string'&&/^[a-f0-9]{8}(?:-[a-f0-9]{4}){3}-[a-f0-9]{12}$/i.test(v);
const fail=(message,status=400)=>{throw Object.assign(Error(message),{status});};
const validParty=p=>p&&Object.keys(p).every(k=>['kind','id'].includes(k))&&(p.kind==='clan'&&uuid(p.id)||p.kind==='politics'&&PUBLIC_OFFICES.some(o=>o.key===p.id));
const rows=r=>r.map(s=>({partyKey:s.party_key,startsAt:Number(s.starts_at),endsAt:Number(s.ends_at)}));
const project=(r,slots=[])=>({id:r.id,reference:'WAR-'+r.id.toUpperCase(),mode:r.mode,title:r.title,message:r.message,parties:JSON.parse(r.parties_json),state:r.state,revision:Number(r.revision),selections:rows(slots),calendarEventId:r.calendar_event_id,createdAt:Number(r.created_at),block:agreedWarBlock(JSON.parse(r.parties_json),rows(slots)),combatReady:false});
const stableId=(id,party)=>{const h=createHash('sha256').update(id+':'+party).digest('hex');return h.slice(0,8)+'-'+h.slice(8,12)+'-4'+h.slice(13,16)+'-a'+h.slice(17,20)+'-'+h.slice(20,32);};
export function createWarExchange(central,store,{authenticate=r=>identity(r,central),authorize=createEventAuthority(central),origin='https://cp.dunerealms.com',clock=Date.now,resolveCampaign=null,resolveRoster=null,allowBlock=async()=>true,reserveBlock=async()=>true,muster=null}={}){
 async function parties(){
  const clans=(await central.prepare('SELECT id,name FROM site_clans WHERE active=1 ORDER BY name LIMIT 501').all()).results;
  if(clans.length>500)fail('The clan register needs a larger view.',409);
  return [...clans.map(c=>({kind:'clan',id:c.id,name:c.name})),...PUBLIC_OFFICES.map(o=>({kind:'politics',id:o.key,name:o.scope||o.name||o.key}))];
 }
 const audit=(tx,id,actor,action,details)=>tx.query('INSERT INTO jarvis_war_history VALUES(?,?,?,?,?,?)',[randomUUID(),id,actor.id,action,JSON.stringify(details),clock()]);
 const reply=(body,status=200)=>Response.json(body,{status,headers:{'Cache-Control':'private, no-store',Vary:'Cookie'}});
 return async request=>{try{
  const actor=await authenticate(request);if(!actor)return reply({message:'Sign in to open the War Exchange.'},401);
  if(!store)return reply({message:'War proposal records are unavailable.'},503);
  const url=new URL(request.url);
  if(request.method==='GET'){
   if([...url.searchParams.keys()].some(k=>!['kind','id'].includes(k)))fail('Invalid War Exchange scope.');
   if(url.searchParams.has('kind')&&!['clan','politics'].includes(url.searchParams.get('kind')))fail('War controls are available only to clans and political offices.',403);
   const choices=await parties(),contexts=[];
   for(const p of choices)if(await authorize(actor,p.kind,p.id))contexts.push(p);
   const kind=url.searchParams.get('kind'),id=url.searchParams.get('id');const context=kind&&id?contexts.find(p=>p.kind===kind&&p.id===id):contexts.find(p=>p.kind===(kind||'clan'))||contexts[0];
   if(!context)return reply({contexts,parties:choices,proposals:[],context:null,canManage:false});
   if(kind&&id&&!contexts.some(p=>p.kind===kind&&p.id===id))fail('Current clan or political deed required.',403);
   const proposals=await store.query('SELECT * FROM jarvis_war_proposals ORDER BY created_at DESC,id LIMIT 501');if(proposals.length>500)fail('Narrow the war proposal register.',409);
   const invited=await store.query('SELECT proposal_id FROM jarvis_war_coalitions WHERE ally_kind=? AND ally_id=?',[context.kind,context.id]);
   const imperialTargets=context.kind==='politics'&&context.id==='emperor'?await imperialClientTargets(central):new Set();
   const visible=proposals.filter(r=>!!imperialDefender(r,imperialTargets)||context.kind==='politics'&&r.mode!=='clan'&&(r.state==='open'||r.mode==='world'&&r.state==='scheduled')||JSON.parse(r.parties_json).some(p=>warPartyKey(p)===warPartyKey(context))||invited.some(a=>a.proposal_id===r.id)),result=[];
   for(const p of visible){
    const proposal=project(p,await store.query('SELECT * FROM jarvis_war_slots WHERE proposal_id=?',[p.id]));proposal.campaignReport=await readWarCampaignReport(store,p.id,clock());
    if(proposal.campaignReport?.raidEscalation){proposal.raidEscalation=proposal.campaignReport.raidEscalation;proposal.block={startsAt:proposal.campaignReport.startsAt,endsAt:proposal.campaignReport.endsAt};}
    proposal.coalitions=await readWarCoalitions(store,p.id,{authorize});proposal.forcedEmperor=proposal.mode==='universal'&&!!await store.first("SELECT id FROM jarvis_war_history WHERE proposal_id=? AND action='rebellion-scheduled'",[p.id]);if(proposal.mode==='universal'){const qualification=await store.first("SELECT created_at FROM jarvis_war_history WHERE proposal_id=? AND action='rebellion-qualified'",[p.id]);if(qualification){proposal.rebellionDeadline=Number(qualification.created_at)+REBELLION_SCHEDULING_DEADLINE;proposal.rebellionLatest=Number(qualification.created_at)+2*REBELLION_SCHEDULING_DEADLINE;}}proposal.imperialProtection=imperialDefender(p,imperialTargets);
    if(muster){proposal.canIntervene=await muster.canIntervene(store,p,actor,context);proposal.muster=await muster.viewTeam(store,p,actor,context);if(proposal.muster?.editable)proposal.roster={capacity:proposal.muster.capacity,selected:proposal.muster.selected,candidates:proposal.muster.candidates};}else if(resolveRoster&&p.state==='open'){
     const saved=await store.first('SELECT selection_json FROM jarvis_war_rosters WHERE proposal_id=? AND party_key=?',[p.id,warPartyKey(context)]);
     // Only the acting side sees its verified identities. Opposing rosters stay private.
     proposal.roster=await resolveRoster(context,p.mode,undefined,{...proposal,allies:proposal.coalitions.filter(a=>a.accepted)});
     if(proposal.roster&&saved){const selection=JSON.parse(saved.selection_json),available=new Set(proposal.roster.candidates.map(m=>m.uuid));proposal.roster.selected=selection;proposal.roster.needsReview=selection.some(id=>!available.has(id));}
    }
    result.push(proposal);
   }
   return reply({contexts,parties:choices,proposals:result,context,canManage:true,blockMinutes:60});
  }
  if(request.method!=='POST')return reply({message:'Method not allowed.'},405);
  if(url.search||request.headers.get('origin')!==origin)fail('Origin rejected.',403);
  if(!/^application\/json(?:;|$)/i.test(request.headers.get('content-type')||''))fail('JSON required.',415);
  const raw=await request.text();if(raw.length>12000)fail('Proposal too large.',413);let input;try{input=JSON.parse(raw);}catch{fail('Invalid proposal.');}
  if(!input||!['publish','select','withdraw','roster','ally','launch','intervene','intervene-launch','imperial-protection'].includes(input.action)||!uuid(input.requestId)||!validParty(input.party))fail('Choose a current organisation and request.');
  if(!await authorize(actor,input.party.kind,input.party.id))fail('Current clan or political deed required.',403);
  const choices=await parties();
  return reply(await store.transaction(async tx=>{
   // Serialize consent changes across proposals, so a party cannot book two wars
   // concurrently through different proposal row locks.
   await tx.query('INSERT INTO jarvis_war_calendar_guard(id) VALUES(1) ON DUPLICATE KEY UPDATE id=VALUES(id)');
   await tx.first('SELECT id FROM jarvis_war_calendar_guard WHERE id=1 FOR UPDATE');
   if(!await authorize(actor,input.party.kind,input.party.id))fail('Your organisation authority changed.',403);
   if(input.action==='publish'){
    if(!Object.hasOwn(WAR_MODES,input.mode)||!Array.isArray(input.parties)||input.parties.length!==WAR_MODES[input.mode].parties||!input.parties.every(validParty)||new Set(input.parties.map(warPartyKey)).size!==input.parties.length||!input.parties.some(p=>warPartyKey(p)===warPartyKey(input.party))||typeof input.title!=='string'||input.title.trim().length<3||input.title.length>100||typeof input.message!=='string'||input.message.length>1000||/[\x00-\x1f\x7f]/.test(input.title)||/[\x00-\x08\x0b\x0c\x0e-\x1f\x7f]/.test(input.message))fail('Review the war mode, parties, title and terms.');
    if(input.mode==='clan'&&input.parties.some(p=>p.kind!=='clan')||input.mode!=='clan'&&input.parties.some(p=>p.kind!=='politics'))fail('Clan wars require clans; larger wars require political sides.');
    if(input.mode!=='clan')politicalWarParties(input.mode,input.parties);
    let selected=input.parties.map(p=>choices.find(c=>warPartyKey(c)===warPartyKey(p)));if(selected.some(p=>!p))fail('An organisation is no longer available.',409);
    if(input.mode!=='clan')selected=politicalWarParties(input.mode,selected);
    const encoded=JSON.stringify(selected),prior=await tx.first('SELECT * FROM jarvis_war_proposals WHERE request_id=? FOR UPDATE',[input.requestId]);
    if(prior){if(prior.actor_id!==actor.id||prior.scope_kind!==input.party.kind||prior.scope_id!==input.party.id||prior.mode!==input.mode||prior.title!==input.title.trim()||prior.message!==input.message||prior.parties_json!==encoded)fail('Proposal reference conflict.',409);return {proposal:project(prior,await tx.query('SELECT * FROM jarvis_war_slots WHERE proposal_id=?',[prior.id])),replayed:true};}
    const id=randomUUID(),now=clock();await tx.query("INSERT INTO jarvis_war_proposals VALUES(?,?,?,?,?,?,?,?,?,'open',1,NULL,?,?)",[id,input.requestId,actor.id,input.party.kind,input.party.id,input.mode,input.title.trim(),input.message,encoded,now,now]);await audit(tx,id,actor,'published',{parties:selected,mode:input.mode});
    return {proposal:project(await tx.first('SELECT * FROM jarvis_war_proposals WHERE id=?',[id]))};
   }
   if(!uuid(input.id)||!Number.isSafeInteger(input.revision))fail('Choose a current proposal.');
   const current=await tx.first('SELECT * FROM jarvis_war_proposals WHERE id=? FOR UPDATE',[input.id]);if(!current)fail('Proposal unavailable.',404);
   const members=JSON.parse(current.parties_json);
   if(input.action==='imperial-protection'){const result=await imperialClientDecision(central,tx,current,actor,input,{now:clock()});return {proposal:project(await tx.first('SELECT * FROM jarvis_war_proposals WHERE id=?',[current.id])),...result};}
   if(input.action==='ally'){
    if(!validParty(input.side)||!validParty(input.ally))fail('Choose current coalition organisations.');
    const result=await changeWarCoalition(tx,{proposal:current,input,actor,authorize,choices,now:clock()});
    return {proposal:project(await tx.first('SELECT * FROM jarvis_war_proposals WHERE id=?',[current.id])),...result};
   }
   if(muster&&['intervene','intervene-launch'].includes(input.action)){const result=await muster.intervention(tx,current,actor,input.party,input);return {proposal:project(await tx.first('SELECT * FROM jarvis_war_proposals WHERE id=?',[current.id])),...result};}
   if(muster&&input.action==='roster'&&!members.some(p=>warPartyKey(p)===warPartyKey(input.party))){const saved=await muster.save(tx,current,actor,input.party,input);return {proposal:project(await tx.first('SELECT * FROM jarvis_war_proposals WHERE id=?',[current.id])),...saved};}
   if(!members.some(p=>warPartyKey(p)===warPartyKey(input.party)))fail('Only a named party can respond.',403);
   const coalitionProposal={id:current.id,parties:members,allies:(await readWarCoalitions(tx,current.id,{authorize})).filter(a=>a.accepted)};
   const selected=await tx.query('SELECT * FROM jarvis_war_slots WHERE proposal_id=?',[current.id]);
   if(input.action==='launch'){if(!muster)fail('War launch is unavailable.',503);const launched=await muster.launch(tx,current,actor,input.party);return {proposal:project(current,selected),...launched};}
   if(input.action==='roster'&&muster){const saved=await muster.save(tx,current,actor,input.party,input);return {proposal:project(await tx.first('SELECT * FROM jarvis_war_proposals WHERE id=?',[current.id]),await tx.query('SELECT * FROM jarvis_war_slots WHERE proposal_id=?',[current.id])),...saved};}
   if(input.action==='roster'){
    if(!Array.isArray(input.players)||input.players.length<1||input.players.length>86||input.players.some(p=>!uuid(p))||new Set(input.players).size!==input.players.length)fail('Choose a unique verified player roster.');
    const key=warPartyKey(input.party),history=await tx.query("SELECT * FROM jarvis_war_history WHERE proposal_id=? AND action='roster-selected'",[current.id]);
    const prior=history.find(h=>JSON.parse(h.details).requestId===input.requestId);
    if(prior){const d=JSON.parse(prior.details);if(prior.actor_id!==actor.id||d.partyKey!==key||JSON.stringify(d.players)!==JSON.stringify(input.players))fail('Roster reference conflict.',409);return {proposal:project(current,selected),replayed:true};}
    if(Number(current.revision)!==input.revision||current.state!=='open')fail('The roster is frozen after agreement. Refresh before responding.',409);
    if(!resolveRoster||!await resolveRoster(input.party,current.mode,input.players,coalitionProposal))fail('Roster selection is not available for this war mode.',409);
    await tx.query('INSERT INTO jarvis_war_rosters VALUES(?,?,?,?,?,?) ON DUPLICATE KEY UPDATE selection_json=VALUES(selection_json),actor_id=VALUES(actor_id),request_id=VALUES(request_id),updated_at=VALUES(updated_at)',[current.id,key,JSON.stringify(input.players),actor.id,input.requestId,clock()]);
    // Changing participants changes the terms: every side must pick its hour again.
    await tx.query('DELETE FROM jarvis_war_slots WHERE proposal_id=?',[current.id]);
    await tx.query('UPDATE jarvis_war_proposals SET revision=revision+1,updated_at=? WHERE id=?',[clock(),current.id]);
    await audit(tx,current.id,actor,'roster-selected',{partyKey:key,players:input.players,requestId:input.requestId});
    return {proposal:project(await tx.first('SELECT * FROM jarvis_war_proposals WHERE id=?',[current.id]))};
   }
   if(input.action==='withdraw'&&current.state==='cancelled'){
    const history=await tx.query("SELECT * FROM jarvis_war_history WHERE proposal_id=? AND action='withdrawn'",[current.id]);
    if(!history.some(h=>h.actor_id===actor.id&&JSON.parse(h.details).requestId===input.requestId&&warPartyKey(JSON.parse(h.details).party)===warPartyKey(input.party)))fail('This proposal was already withdrawn. Refresh before responding.',409);
    return {proposal:project(current,selected),replayed:true};
   }
   if(input.action==='select'){
    if(!Number.isSafeInteger(input.startsAt)||input.startsAt%WAR_BLOCK_MS!==0||input.endsAt!==input.startsAt+WAR_BLOCK_MS)fail('Choose one calendar hour.');
    const replay=selected.find(s=>s.request_id===input.requestId);if(replay){if(replay.party_key!==warPartyKey(input.party)||Number(replay.starts_at)!==input.startsAt||Number(replay.ends_at)!==input.endsAt||replay.actor_id!==actor.id)fail('Calendar reference conflict.',409);return {proposal:project(current,selected),replayed:true};}
   }
   if(Number(current.revision)!==input.revision||!['open','scheduled'].includes(current.state))fail('Proposal changed. Refresh before responding.',409);
   if(input.action==='withdraw'){
    if(current.mode==='universal'&&input.party.kind==='politics'&&input.party.id==='emperor'&&current.scope_id!=='emperor')fail('The defending Emperor cannot veto a Universal Conflict proposal.',409);
    const block=agreedWarBlock(members,rows(selected));if(block&&block.startsAt<=clock())fail('A started war must use its war controls.',409);
    await cancelPreparedWarCampaign(tx,current.id,clock());
    if(current.calendar_event_id){await tx.query("UPDATE jarvis_events SET state='cancelled',revision=revision+1,updated_at=? WHERE id=? AND state='scheduled'",[clock(),current.calendar_event_id]);await tx.query('INSERT INTO jarvis_event_history VALUES(?,?,?,?,?)',[randomUUID(),current.calendar_event_id,actor.id,'cancel',clock()]);}
    await tx.query("UPDATE jarvis_war_proposals SET state='cancelled',revision=revision+1,updated_at=? WHERE id=?",[clock(),current.id]);await audit(tx,current.id,actor,'withdrawn',{party:input.party,requestId:input.requestId});
   }else{
    if(current.state!=='open'||input.startsAt<=clock())fail('Select a future block on an open proposal.',409);
    await tx.query('INSERT INTO jarvis_war_slots VALUES(?,?,?,?,?,?,?) ON DUPLICATE KEY UPDATE starts_at=VALUES(starts_at),ends_at=VALUES(ends_at),actor_id=VALUES(actor_id),request_id=VALUES(request_id),created_at=VALUES(created_at)',[current.id,warPartyKey(input.party),input.startsAt,input.endsAt,actor.id,input.requestId,clock()]);
    let all=await tx.query('SELECT * FROM jarvis_war_slots WHERE proposal_id=?',[current.id]);
    for(const selection of all){const party=members.find(p=>warPartyKey(p)===selection.party_key);if(!party||!await authorize({id:selection.actor_id},party.kind,party.id)){await tx.query('DELETE FROM jarvis_war_slots WHERE proposal_id=? AND party_key=?',[current.id,selection.party_key]);await audit(tx,current.id,actor,'authority-expired',{partyKey:selection.party_key});}}
    all=await tx.query('SELECT * FROM jarvis_war_slots WHERE proposal_id=?',[current.id]);const qualification=await qualifyRebellion(tx,current,all,{muster,authorize,now:clock()});const block=agreedWarBlock(members,rows(all));let eventId=null;
    if(block){
     if(qualification&&block.startsAt>Math.min(clock()+REBELLION_SCHEDULING_DEADLINE,qualification+2*REBELLION_SCHEDULING_DEADLINE))fail('A qualified rebellion must start within 48 hours of the finalized date.',409);
     coalitionProposal.allies=await readWarCoalitions(tx,current.id,{authorize,requireAgreement:true});
     if(!await allowBlock(members,block,clock(),coalitionProposal.allies))fail('The consenting parties have an active Pax Imperialis for this Arrakis calendar block.',409);
     if(!await reserveBlock(members,block,clock()))fail('A participating clan has a paid Imperial raid pending or active. Finish that raid before booking a war.',409);
     if(muster)await muster.validateAgreement(tx,current);
     else if(resolveRoster)for(const saved of await tx.query('SELECT party_key,selection_json FROM jarvis_war_rosters WHERE proposal_id=?',[current.id])){const party=members.find(p=>warPartyKey(p)===saved.party_key);if(!party||!await resolveRoster(party,current.mode,JSON.parse(saved.selection_json),coalitionProposal))fail('A saved roster requires review.',409);}
     for(const party of members){
      const conflict=await tx.first("SELECT p.id FROM jarvis_war_proposals p JOIN jarvis_war_slots s ON s.proposal_id=p.id WHERE p.state='scheduled' AND p.id<>? AND s.party_key=? AND s.starts_at<? AND s.ends_at>? LIMIT 1",[current.id,warPartyKey(party),block.endsAt,block.startsAt]);
      if(conflict)fail('A named party already has a war in this calendar block.',409);
     }
     const event=eventInput({kind:input.party.kind,scopeId:input.party.id,requestId:stableId(current.id,'calendar'),title:current.title,description:'War Exchange · '+members.map(p=>p.name).join(' vs ')+'\n'+current.message,...block,confirmed:true});
     eventId=(await createRealmEventRecord(tx,actor,event,clock())).eventId;
     if(resolveCampaign&&!muster){const saved=await tx.query('SELECT party_key,selection_json FROM jarvis_war_rosters WHERE proposal_id=?',[current.id]),rosters=Object.fromEntries(saved.map(r=>[r.party_key,JSON.parse(r.selection_json)]));const proposal={id:current.id,mode:current.mode,state:'scheduled',parties:members,block,rosters,allies:coalitionProposal.allies};const snapshot=await resolveCampaign(proposal);if(snapshot)await prepareWarCampaign(tx,proposal,snapshot,clock());}
    }
    await tx.query('UPDATE jarvis_war_proposals SET state=?,calendar_event_id=?,revision=revision+1,updated_at=? WHERE id=?',[block?'scheduled':'open',eventId,clock(),current.id]);await audit(tx,current.id,actor,block?'scheduled':'block-selected',{party:input.party,startsAt:input.startsAt,endsAt:input.endsAt});
   }
   const updated=await tx.first('SELECT * FROM jarvis_war_proposals WHERE id=?',[current.id]);return {proposal:project(updated,await tx.query('SELECT * FROM jarvis_war_slots WHERE proposal_id=?',[current.id]))};
  }));
 }catch(error){return reply({message:error.status?error.message:'The War Exchange did not confirm this action. Refresh before retrying.'},error.status||503);}};
}

// The two independently authorized challenger coalitions have a 48-hour normal
// scheduling window. A defending Emperor's absent consent cannot veto a
// qualified rebellion. The system records a forced slot, never a forged vote.
export const REBELLION_SCHEDULING_DEADLINE=48*3600000;
export async function autoScheduleQualifiedRebellions(central,store,{muster,authorize=createEventAuthority(central),allowBlock=async()=>true,clock=Date.now}={}){
 if(!muster)return {scheduled:0};const now=clock(),due=await store.query("SELECT p.id FROM jarvis_war_proposals p JOIN jarvis_war_history h ON h.proposal_id=p.id AND h.action='rebellion-qualified' WHERE p.mode='universal' AND p.state='open' AND h.created_at<=? ORDER BY h.created_at,p.id LIMIT 25",[now-REBELLION_SCHEDULING_DEADLINE]);let scheduled=0;
 for(const row of due){try{await store.transaction(async tx=>{await tx.query('INSERT INTO jarvis_war_calendar_guard(id) VALUES(1) ON DUPLICATE KEY UPDATE id=VALUES(id)');await tx.first('SELECT id FROM jarvis_war_calendar_guard WHERE id=1 FOR UPDATE');const p=await tx.first('SELECT * FROM jarvis_war_proposals WHERE id=? FOR UPDATE',[row.id]);if(!p||p.state!=='open'||p.scope_id==='emperor')return;const qualification=await tx.first("SELECT * FROM jarvis_war_history WHERE proposal_id=? AND action='rebellion-qualified'",[p.id]);if(!qualification||Number(qualification.created_at)+REBELLION_SCHEDULING_DEADLINE>now)return;const parties=politicalWarParties('universal',JSON.parse(p.parties_json)),rebels=parties.filter(x=>x.id!=='emperor'),slots=await tx.query('SELECT * FROM jarvis_war_slots WHERE proposal_id=?',[p.id]),consents=rebels.map(r=>slots.find(s=>s.party_key===warPartyKey(r)));if(consents.some(s=>!s)||Number(consents[0].starts_at)!==Number(consents[1].starts_at))return;for(let i=0;i<rebels.length;i++)if(!await authorize({id:consents[i].actor_id},'politics',rebels[i].id))return;const allies=await readWarCoalitions(tx,p.id,{authorize,requireAgreement:true});await muster.validateAgreement(tx,p);const saved=await tx.query('SELECT party_key,selection_json FROM jarvis_war_rosters WHERE proposal_id=?',[p.id]);if(rebels.some(r=>!JSON.parse(saved.find(s=>s.party_key===warPartyKey(r))?.selection_json||'[]').length))return;
 const earliest=Math.ceil((now+WAR_BLOCK_MS)/WAR_BLOCK_MS)*WAR_BLOCK_MS,preferred=Number(consents[0].starts_at),latest=Number(qualification.created_at)+2*REBELLION_SCHEDULING_DEADLINE,hours=[];if(preferred>=earliest&&preferred<=latest)hours.push(preferred);for(let hour=earliest;hour<=latest;hour+=WAR_BLOCK_MS)if(hour!==preferred)hours.push(hour);let block=null;for(const start of hours){const candidate={startsAt:start,endsAt:start+WAR_BLOCK_MS};if(!await allowBlock(parties,candidate,now,allies))continue;let conflict=false;for(const r of parties){if(await tx.first("SELECT p.id FROM jarvis_war_proposals p JOIN jarvis_war_slots s ON s.proposal_id=p.id WHERE p.state='scheduled' AND p.id<>? AND s.party_key=? AND s.starts_at<? AND s.ends_at>? LIMIT 1",[p.id,warPartyKey(r),candidate.endsAt,candidate.startsAt])){conflict=true;break;}}if(!conflict){block=candidate;break;}}if(!block)return;
 for(const consent of consents)await tx.query('UPDATE jarvis_war_slots SET starts_at=?,ends_at=? WHERE proposal_id=? AND party_key=?',[block.startsAt,block.endsAt,p.id,consent.party_key]);await tx.query('INSERT INTO jarvis_war_slots VALUES(?,?,?,?,?,?,?) ON DUPLICATE KEY UPDATE starts_at=VALUES(starts_at),ends_at=VALUES(ends_at),actor_id=VALUES(actor_id),request_id=VALUES(request_id),created_at=VALUES(created_at)',[p.id,'politics:emperor',block.startsAt,block.endsAt,STAFF_OFFICE_ACCOUNT_ID,stableId(p.id,'forced-imperial-slot'),now]);const event=eventInput({kind:'politics',scopeId:rebels[0].id,requestId:stableId(p.id,'calendar'),title:p.title,description:'War Exchange · qualified rebellion scheduled after the Imperial response deadline.\n'+p.message,...block,confirmed:true});const eventId=(await createRealmEventRecord(tx,{id:STAFF_OFFICE_ACCOUNT_ID},event,now)).eventId;await tx.query("UPDATE jarvis_war_proposals SET state='scheduled',calendar_event_id=?,revision=revision+1,updated_at=? WHERE id=?",[eventId,now,p.id]);await tx.query('INSERT INTO jarvis_war_history VALUES(?,?,?,?,?,?)',[randomUUID(),p.id,STAFF_OFFICE_ACCOUNT_ID,'rebellion-scheduled',JSON.stringify({deadline:Number(qualification.created_at)+REBELLION_SCHEDULING_DEADLINE,challengerConsent:consents.map(s=>({partyKey:s.party_key,actorId:s.actor_id,requestedAt:Number(s.starts_at)})),forcedImperial:true,...block}),now]);scheduled++;
 });}catch(error){if(!error.status)throw error;}}
 return {scheduled};
}

async function qualifyRebellion(tx,proposal,slots,{muster,authorize,now}){if(!muster||proposal.mode!=='universal'||proposal.scope_id==='emperor')return null;const previous=await tx.first("SELECT created_at FROM jarvis_war_history WHERE proposal_id=? AND action='rebellion-qualified'",[proposal.id]);if(previous)return Number(previous.created_at);const rebels=JSON.parse(proposal.parties_json).filter(p=>p.id!=='emperor'),consents=rebels.map(r=>slots.find(s=>s.party_key===warPartyKey(r)));if(rebels.length!==2||consents.some(s=>!s)||Number(consents[0].starts_at)!==Number(consents[1].starts_at))return null;for(let i=0;i<rebels.length;i++)if(!await authorize({id:consents[i].actor_id},'politics',rebels[i].id))return null;const saved=await tx.query('SELECT party_key,selection_json FROM jarvis_war_rosters WHERE proposal_id=?',[proposal.id]);if(rebels.some(r=>!JSON.parse(saved.find(s=>s.party_key===warPartyKey(r))?.selection_json||'[]').length))return null;try{await readWarCoalitions(tx,proposal.id,{authorize,requireAgreement:true});await muster.validateAgreement(tx,proposal);}catch(error){if(error.status)return null;throw error;}await tx.query('INSERT INTO jarvis_war_history VALUES(?,?,?,?,?,?)',[randomUUID(),proposal.id,STAFF_OFFICE_ACCOUNT_ID,'rebellion-qualified',JSON.stringify({challengers:rebels.map(r=>r.id),requestedAt:Number(consents[0].starts_at),deadline:now+REBELLION_SCHEDULING_DEADLINE}),now]);return now;}
