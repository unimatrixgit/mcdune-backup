import {randomUUID} from 'node:crypto';
import {approvedForcedStart} from './election-rallies.mjs';
import {ELECTION_RULES} from '../control-panel/public/election-rules.mjs';
import {PUBLIC_OFFICES} from './public-government.mjs';
import {currentNaib} from './naib-membership.mjs';
export const OFFICE_TRANSFER_SCHEMA=`CREATE TABLE IF NOT EXISTS jarvis_office_transfer_jobs(auction_id CHAR(36) PRIMARY KEY,source_id CHAR(36) NOT NULL,office_key VARCHAR(32) NOT NULL,winner_id CHAR(36) NOT NULL,method VARCHAR(16) NOT NULL,state VARCHAR(16) NOT NULL,created_at BIGINT NOT NULL)`;
export const officeForTrigger=trigger=>PUBLIC_OFFICES.find(o=>o.kind===trigger.kind&&o.faction===trigger.faction);
export async function queueOfficeTransfer(tx,{auctionId,sourceId,officeKey,winnerId,method},now){
 await tx.query("INSERT INTO jarvis_office_transfer_jobs(auction_id,source_id,office_key,winner_id,method,state,created_at) VALUES(?,?,?,?,?,'queued',?)",[auctionId,sourceId,officeKey,winnerId,method,now]);return {pending:true};
}
export async function applyOfficeAuctionTransfer(central,job,{clock=Date.now}={}){
 return central.transaction(async tx=>{
  const trigger=await tx.first('SELECT * FROM political_auction_triggers WHERE round_id=? FOR UPDATE',[job.source_id]);
  if(!trigger||trigger.auction_id!==job.auction_id||!JSON.parse(trigger.candidate_ids).includes(job.winner_id))throw Error('Office auction source mismatch');
  const office=officeForTrigger(trigger);if(!office||office.key!==job.office_key)throw Error('Office auction scope mismatch');
  // Same lock as the existing office ledger: no concurrent resignation/appointment.
  const scope=trigger.kind+':'+trigger.faction;await tx.query('INSERT INTO political_office_locks(scope) VALUES(?) ON DUPLICATE KEY UPDATE scope=VALUES(scope)',[scope]);await tx.first('SELECT scope FROM political_office_locks WHERE scope=? FOR UPDATE',[scope]);
  const existing=await tx.first('SELECT * FROM political_office_terms WHERE round_id=?',[job.auction_id]);
  if(existing){if(existing.user_id!==job.winner_id)throw Error('Conflicting office transfer');return{termId:existing.id,replayed:true};}
  const candidates=JSON.parse(trigger.application_ids);let application=await tx.first("SELECT p.* FROM political_applications p JOIN site_accounts a ON a.id=p.user_id JOIN site_game_links l ON l.user_id=p.user_id AND LOWER(l.minecraft_uuid)=p.player_uuid WHERE p.user_id=? AND p.kind=? AND p.faction=? AND p.election_start=? AND p.status='submitted' AND a.password_hash NOT LIKE '!%'",[job.winner_id,trigger.kind,trigger.faction,trigger.election_start]);
  if(!candidates.length){const vacancy=await tx.first("SELECT i.player_uuid FROM political_auction_identities i JOIN site_accounts a ON a.id=i.user_id JOIN site_game_links l ON l.user_id=i.user_id AND LOWER(l.minecraft_uuid)=i.player_uuid WHERE i.source_id=? AND i.user_id=? AND a.password_hash NOT LIKE '!%'",[job.source_id,job.winner_id]);if(!vacancy)throw Error('Vacancy winner identity changed');application={id:null,player_uuid:vacancy.player_uuid};}else if(!application||!candidates.includes(application.id))throw Error('Winning candidature is no longer eligible');
  const now=clock(),start=Number(trigger.election_start),period=ELECTION_RULES[trigger.kind].weeks*604800000,first=Date.parse(ELECTION_RULES[trigger.kind].first),forced=await approvedForcedStart({query:tx.query.bind(tx),electionRalliesEnabled:central.electionRalliesEnabled},trigger.kind,start),expiry=forced?first+(Math.floor((start-first)/period)+1)*period:start+period;if(now>=expiry)throw Error('The office term already ended');
  if(trigger.kind==='naib_chair'&&!await currentNaib(tx,job.winner_id,{lock:true}))throw Error('The chair must remain a current Naib');
  const prior=await tx.first('SELECT * FROM political_office_terms WHERE kind=? AND faction=? ORDER BY starts_at DESC,id DESC LIMIT 1 FOR UPDATE',[trigger.kind,trigger.faction]);
  if(prior&&Number(prior.election_start)>Number(trigger.election_start))throw Error('A newer election already governs this office');
  await tx.query("UPDATE political_office_terms SET outcome='superseded',expires_at=? WHERE kind=? AND faction=? AND outcome='winner' AND expires_at>?",[now,trigger.kind,trigger.faction,now]);
  const id=randomUUID();await tx.query("INSERT INTO political_office_terms(id,kind,faction,election_start,round_id,application_id,user_id,player_uuid,office,starts_at,expires_at,outcome,streak) VALUES(?,?,?,?,?,?,?,?,?,?,?,'winner',1)",[id,trigger.kind,trigger.faction,trigger.election_start,job.auction_id,application.id,job.winner_id,application.player_uuid,office.office,now,expiry]);
  await tx.query('INSERT INTO political_office_events(id,term_id,event,payload,created_at) VALUES(?,?,?,?,?)',[randomUUID(),id,'auction_awarded',JSON.stringify({auctionId:job.auction_id,method:job.method,previousTermId:prior?.id||null}),now]);
  await tx.query("UPDATE political_auction_triggers SET state='awarded' WHERE round_id=?",[job.source_id]);return{termId:id,replayed:false};
 });
}
