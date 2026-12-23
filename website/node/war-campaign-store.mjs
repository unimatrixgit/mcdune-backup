import {createWarCampaign,captureWarProvince,warCampaignReport} from './war-campaign-model.mjs';
import {warPartyKey} from '../control-panel/public/war-exchange-policy.mjs';
import {queueWarSettlement} from './war-settlement-jobs.mjs';
import {randomUUID} from 'node:crypto';
export const WAR_CAMPAIGN_SCHEMA=`CREATE TABLE IF NOT EXISTS jarvis_war_campaigns(id CHAR(36) PRIMARY KEY,snapshot_json MEDIUMTEXT NOT NULL,revision INTEGER NOT NULL,starts_at BIGINT NOT NULL,ends_at BIGINT NOT NULL,updated_at BIGINT NOT NULL) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4`;
const conflict=message=>{throw Object.assign(Error(message),{status:409});};

// Only a server-side domain resolver may prepare this snapshot. It must resolve
// current claims, rosters and MILCLAN deeds; no website endpoint accepts it.
// Caller holds the shared War Exchange calendar guard for cross-proposal writes.
export async function prepareWarCampaign(tx,proposal,snapshot,now=Date.now(),{launch=false}={}){
 if(proposal.state!=='scheduled'||!proposal.block||(launch?now<proposal.block.startsAt||now>=proposal.block.endsAt:proposal.block.startsAt<=now))conflict('Agree a future calendar block before preparing deployment.');
 if(snapshot.teams.length!==proposal.parties.length||snapshot.teams.some((t,i)=>!t.party||warPartyKey(t.party)!==warPartyKey(proposal.parties[i])))conflict('Campaign sides must match the agreed proposal.');
 const campaign=createWarCampaign({...snapshot,id:proposal.id,mode:proposal.mode,...proposal.block,...(launch?{launchedAt:now}:{})});
 const previous=await tx.first('SELECT * FROM jarvis_war_campaigns WHERE id=? FOR UPDATE',[campaign.id]);
 if(previous){const recorded=JSON.parse(previous.snapshot_json);if(recorded.revision!==1||JSON.stringify(recorded)!==JSON.stringify(campaign))conflict('Deployment already has a different verified snapshot.');return {campaign:recorded,replayed:true};}
 const players=new Set(campaign.teams.flatMap(t=>t.roster.map(p=>p.uuid))),homes=new Set(campaign.provinces.map(p=>p.id));
 const overlapping=await tx.query('SELECT snapshot_json FROM jarvis_war_campaigns WHERE id<>? AND starts_at<? AND ends_at>?',[campaign.id,campaign.endsAt,campaign.startsAt]);
 for(const row of overlapping){const other=JSON.parse(row.snapshot_json);if(other.cancelledAt!=null||other.winnerSideId)continue;if(other.teams.some(t=>t.roster.some(p=>players.has(p.uuid)))||other.provinces.some(p=>homes.has(p.id)))conflict('A player or Home Block is already deployed in this calendar block.');}
 await tx.query('INSERT INTO jarvis_war_campaigns VALUES(?,?,?,?,?,?)',[campaign.id,JSON.stringify(campaign),campaign.revision,campaign.startsAt,campaign.endsAt,now]);
 return {campaign,replayed:false};
}

// One commit path for normal muster launch and a separately authorised automatic
// raid escalation. Callers retain their original permission/calendar validation.
export async function launchVerifiedWarCampaign(tx,proposal,snapshot,now,actorId,{automatic=false}={}){
 const result=await prepareWarCampaign(tx,proposal,snapshot,now,{launch:true});
 await tx.query('UPDATE jarvis_war_roster_keys SET closed_at=COALESCE(closed_at,?) WHERE war_id=?',[now,proposal.id]);
 if(!result.replayed)await tx.query('INSERT INTO jarvis_war_history VALUES(?,?,?,?,?,?)',[randomUUID(),proposal.id,actorId,'launched',JSON.stringify({automatic,launchedAt:now,rosters:proposal.rosters,...(snapshot.raidEscalation?{raidEscalation:snapshot.raidEscalation}:{})}),now]);
 return {warId:proposal.id,launchedAt:now,replayed:result.replayed};
}

export async function readWarCampaignReport(store,id,now=Date.now()){
 const row=await store.first('SELECT snapshot_json FROM jarvis_war_campaigns WHERE id=?',[id]);
 if(!row)return null;const report=warCampaignReport(JSON.parse(row.snapshot_json),now);
 if(report.winnerSideId){const job=await store.first('SELECT state FROM jarvis_war_settlement_jobs WHERE campaign_id=?',[id]);report.settlement={state:job?.state||'pending'};}
 return report;
}

export async function cancelPreparedWarCampaign(tx,id,now=Date.now()){
 const row=await tx.first('SELECT * FROM jarvis_war_campaigns WHERE id=? FOR UPDATE',[id]);if(!row)return;
 const campaign=JSON.parse(row.snapshot_json);if(campaign.cancelledAt!=null)return;
 if(now>=campaign.startsAt||campaign.winnerSideId)conflict('Use active campaign controls after deployment starts.');
 campaign.cancelledAt=now;campaign.revision++;
 await tx.query('UPDATE jarvis_war_campaigns SET snapshot_json=?,revision=?,updated_at=? WHERE id=?',[JSON.stringify(campaign),campaign.revision,now,id]);
}

// The native producer's identity, position, source server and current deed/claim
// must be revalidated by verifyCapture. No verifier means no capture adapter.
export function createWarCaptureService(store,{verifyCapture,clock=Date.now}={}){
 if(typeof verifyCapture!=='function')throw TypeError('A current native capture verifier is required.');
 return async(id,event)=>store.transaction(async tx=>{
  const row=await tx.first('SELECT * FROM jarvis_war_campaigns WHERE id=? FOR UPDATE',[id]);if(!row)conflict('Campaign deployment not found.');
  const campaign=JSON.parse(row.snapshot_json);
  const result=captureWarProvince(campaign,event,clock());
  if(!result.replayed&&await verifyCapture(campaign,event)!==true)conflict('The native capture could not be verified.');
  if(!result.replayed)await tx.query('UPDATE jarvis_war_campaigns SET snapshot_json=?,revision=?,updated_at=? WHERE id=?',[JSON.stringify(result.campaign),result.campaign.revision,clock(),id]);
  if(result.campaign.winnerSideId)await queueWarSettlement(tx,id,clock());
  return {report:warCampaignReport(result.campaign,clock()),replayed:result.replayed};
 });
}
