import {naibProposal,NAIB_COUNCIL_DECISIONS} from '../control-panel/public/naib-council-policy.mjs';
import {STAFF_OFFICE_ACCOUNT_ID} from './organisation-keys.mjs';
import {currentNaib,naibSeats} from './naib-membership.mjs';
import {JarvisError} from './jarvis-listings.mjs';
const uuid=v=>typeof v==='string'&&/^[a-f0-9]{8}(?:-[a-f0-9]{4}){3}-[a-f0-9]{12}$/i.test(v);
export async function readCurrentCouncilAccords(db,seats,actor,now){
 const policies=NAIB_COUNCIL_DECISIONS.filter(d=>d.durationMs),kinds=policies.map(d=>d.kind),since=now-Math.max(...policies.map(d=>d.durationMs)),rows=await db.query("SELECT d.* FROM jarvis_council_dossiers d JOIN jarvis_council_events e ON e.dossier_id=d.id AND e.event_type='decision_recorded' WHERE d.state='closed' AND d.result='yes' AND d.kind IN ("+kinds.map(()=>'?').join(',')+") AND e.created_at>? ORDER BY d.closes_at DESC,d.id LIMIT 1001",[...kinds,since]);
 if(rows.length>1000||new Set(rows.map(d=>d.id)).size!==rows.length)throw new JarvisError('Council accord records require review.',503);if(!rows.length)return[];
 const votes=await db.query('SELECT dossier_id,clan_id,user_id,choice FROM jarvis_council_votes WHERE dossier_id IN ('+rows.map(()=>'?').join(',')+')',rows.map(d=>d.id));return readCouncilAccords(db,rows,seats,votes,actor,now);
}
export async function readCouncilAccords(db,dossiers,seats,votes,actor,now){
 const accords=[],current=new Map(seats.map(s=>[s.clan_id,s]));
 for(const dossier of dossiers){const policy=naibProposal(dossier.kind);if(!policy?.durationMs||dossier.state!=='closed'||dossier.result!=='yes')continue;
  const events=await db.query('SELECT actor_id,event_type,payload,created_at FROM jarvis_council_events WHERE dossier_id=? ORDER BY created_at,id',[dossier.id]),opened=events.find(e=>e.event_type==='proposal_recorded'),closed=events.find(e=>e.event_type==='decision_recorded');if(!opened||!closed)continue;const proof=JSON.parse(opened.payload),result=JSON.parse(closed.payload);
  if(proof.decisionId!==policy.id||proof.agreementMs!==policy.durationMs||proof.funding?.feeMinor!==String(policy.feeMinor)||proof.funding.xp!==policy.xp||result.result!=='yes'||Number(closed.created_at)<Number(dossier.closes_at))continue;
  const key=(await db.query("SELECT id FROM organisation_keys WHERE id=? AND account_id=? AND key_type='entity-state' AND scope_id=? AND revoked_at IS NULL",[proof.funding.keyId,STAFF_OFFICE_ACCOUNT_ID,'state:naib-council:'+dossier.request_id]))[0];if(!key)continue;
  const withdrawn=new Set(events.filter(e=>e.event_type==='pact_withdrawal').map(e=>JSON.parse(e.payload).clanId)),known=new Set(JSON.parse(dossier.electorate)),participants=votes.filter(v=>v.dossier_id===dossier.id&&v.choice==='yes'&&known.has(v.clan_id)&&current.get(v.clan_id)?.user_id===v.user_id&&!withdrawn.has(v.clan_id)).map(v=>({id:v.clan_id,name:current.get(v.clan_id).clan_name,tag:current.get(v.clan_id).tag,own:v.user_id===actor.id})),endsAt=Number(closed.created_at)+policy.durationMs;
  accords.push({id:dossier.id,decisionId:policy.id,kind:dossier.kind,title:dossier.title,terms:dossier.message,participants,startsAt:Number(closed.created_at),endsAt,state:now>=endsAt?'expired':participants.length<2?'insufficient-current-consent':'active',canWithdraw:now<endsAt&&participants.some(p=>p.own)});
 }return accords;
}
export async function withdrawCouncilAccord(db,actor,input,{clock=Date.now,event}={}){
 if(!input||Object.keys(input).sort().join(',')!=='confirmed,dossierId,requestId'||input.confirmed!==true||!uuid(input.dossierId)||!uuid(input.requestId))throw new JarvisError('Confirm leaving this Council accord.',400);
 return db.transaction(async tx=>{const dossier=await tx.first('SELECT * FROM jarvis_council_dossiers WHERE id=? FOR UPDATE',[input.dossierId]);if(!dossier)throw new JarvisError('Council accord not found.',404);const seat=await currentNaib(tx,actor.id,{lock:true});if(!seat)throw new JarvisError('Current independent sietch ownership required.',403);
  const history=await tx.query("SELECT actor_id,payload FROM jarvis_council_events WHERE dossier_id=? AND event_type='pact_withdrawal'",[dossier.id]),previous=history.find(h=>JSON.parse(h.payload).requestId===input.requestId);if(previous){if(previous.actor_id!==actor.id||JSON.parse(previous.payload).clanId!==seat.clan_id)throw new JarvisError('Withdrawal reference conflict.',409);return{withdrawn:true,replayed:true};}
  const now=clock(),accord=(await readCouncilAccords(tx,[dossier],await naibSeats(tx),await tx.query('SELECT dossier_id,clan_id,user_id,choice FROM jarvis_council_votes WHERE dossier_id=?',[dossier.id]),actor,now))[0];if(!accord?.canWithdraw)throw new JarvisError('This sietch has no current consent to withdraw.',409);
  await event(tx,dossier.id,actor.id,'pact_withdrawal',{requestId:input.requestId,clanId:seat.clan_id,decisionId:accord.decisionId},now);return{withdrawn:true,replayed:false};
 });
}
