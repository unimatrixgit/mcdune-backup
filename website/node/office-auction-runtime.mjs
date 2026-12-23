import {POLITICAL_APPOINTMENT_SCHEMA} from './political-appointments.mjs';
import {currentNaib} from './naib-membership.mjs';
import {POLITICAL_SUCCESSION_SCHEMA,queueVacantOfficeAuction} from './political-succession.mjs';
import {createOfficeAuctions,OFFICE_AUCTION_SCHEMA} from './jarvis-office-auctions.mjs';
import {createAuctionPayments,AUCTION_HOLD_SCHEMA} from './jarvis-auction-payments.mjs';
import {createPostbankAuthority} from './postbank-authority.mjs';
import {queueOfficeTransfer,applyOfficeAuctionTransfer,officeForTrigger,OFFICE_TRANSFER_SCHEMA} from './political-auction-transfer.mjs';
export async function initializeOfficeAuctionRuntime(central,bank){
 if(!bank)return;
 for(const sql of [...POLITICAL_SUCCESSION_SCHEMA,...POLITICAL_APPOINTMENT_SCHEMA])await central.query(sql);
 central.politicalAppointmentsEnabled=true;
 for(const sql of [...OFFICE_AUCTION_SCHEMA,AUCTION_HOLD_SCHEMA,OFFICE_TRANSFER_SCHEMA])await bank.query(sql);
 // A resignation may produce another appointment within the same election cycle.
 const index=await central.query("SELECT INDEX_NAME FROM information_schema.STATISTICS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='political_office_terms' AND INDEX_NAME='office_cycle' LIMIT 1");
 if(index.length)try{await central.query('ALTER TABLE political_office_terms DROP INDEX office_cycle');}catch(error){if(error.errno!==1091)throw error;}
 const lookup=await central.query("SELECT INDEX_NAME FROM information_schema.STATISTICS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='political_office_terms' AND INDEX_NAME='office_cycle_history' LIMIT 1");if(!lookup.length)try{await central.query('CREATE INDEX office_cycle_history ON political_office_terms(kind,faction,election_start,starts_at)');}catch(error){if(error.errno!==1061)throw error;}
}
export function createOfficeAuctionRuntime(central,bank,{clock=Date.now,authority=createPostbankAuthority(central,{bank})}={}){
 if(!bank)return null;
 const payments=createAuctionPayments(bank,authority,{clock});
 const eligible=async(tx,actor,row)=>{
  const trigger=await central.prepare('SELECT * FROM political_auction_triggers WHERE round_id=?').bind(row.source_id).first();
  if(!trigger||!JSON.parse(trigger.candidate_ids).includes(actor.id)||!officeForTrigger(trigger)||Number(trigger.election_start)+4*7*86400000<=clock())return false;
  if(trigger.kind==='naib_chair'&&!await currentNaib(central,actor.id))return false;
  if(!JSON.parse(trigger.application_ids).length){const person=await central.prepare("SELECT i.player_uuid,c.faction,a.role FROM political_auction_identities i JOIN site_accounts a ON a.id=i.user_id JOIN site_game_links l ON l.user_id=i.user_id AND LOWER(l.minecraft_uuid)=i.player_uuid LEFT JOIN site_character_choices c ON c.user_id=i.user_id AND c.minecraft_uuid=l.minecraft_uuid WHERE i.source_id=? AND i.user_id=? AND a.password_hash NOT LIKE '!%' AND a.role NOT IN ('official_account','memorial')").bind(row.source_id,actor.id).first();return !!person&&(trigger.kind!=='house'||person.faction===trigger.faction);}
  const candidate=await central.prepare("SELECT p.id FROM political_applications p JOIN site_accounts a ON a.id=p.user_id JOIN site_game_links l ON l.user_id=p.user_id AND LOWER(l.minecraft_uuid)=p.player_uuid WHERE p.user_id=? AND p.kind=? AND p.faction=? AND p.election_start=? AND p.status='submitted' AND a.role NOT IN ('official_account','memorial') AND a.password_hash NOT LIKE '!%' LIMIT 1").bind(actor.id,trigger.kind,trigger.faction,trigger.election_start).first();
  return !!candidate&&JSON.parse(trigger.application_ids).includes(candidate.id);
 };
 const service=createOfficeAuctions(bank,{...payments,eligible,clock,award:(tx,input)=>queueOfficeTransfer(tx,input,clock())});
 async function process(){let failed=0,opened=0,closed=0,transferred=0;
  const vacancies=(await central.prepare("SELECT * FROM political_succession_flows WHERE state='queued' ORDER BY created_at,id LIMIT 25").all()).results;for(const flow of vacancies)try{await queueVacantOfficeAuction(central,flow,{clock});}catch{failed++;}
  const triggers=(await central.prepare("SELECT * FROM political_auction_triggers WHERE state='queued' ORDER BY created_at,round_id LIMIT 25").all()).results;
  for(const trigger of triggers)try{const office=officeForTrigger(trigger);if(!office)throw Error('Unknown office');const result=await service.open({sourceId:trigger.round_id,officeKey:office.key,candidateIds:JSON.parse(trigger.candidate_ids),opensAt:Number(trigger.opens_at)});await central.prepare("UPDATE political_auction_triggers SET state='opened',auction_id=? WHERE round_id=? AND state='queued'").bind(result.id,trigger.round_id).run();opened++;}catch{failed++;}
  const due=await bank.query("SELECT id FROM jarvis_office_auctions WHERE state='open' AND closes_at<=? ORDER BY closes_at,id LIMIT 25",[clock()]);for(const row of due)try{await service.close(row.id);closed++;}catch{failed++;}
  const jobs=await bank.query("SELECT * FROM jarvis_office_transfer_jobs WHERE state='queued' ORDER BY created_at,auction_id LIMIT 25");
  for(const job of jobs)try{await applyOfficeAuctionTransfer(central,job,{clock});await bank.transaction(async tx=>{const auction=await tx.first('SELECT * FROM jarvis_office_auctions WHERE id=? FOR UPDATE',[job.auction_id]);if(!auction||auction.winner_id!==job.winner_id)throw Error('Award reconciliation mismatch');await tx.query("UPDATE jarvis_office_transfer_jobs SET state='done' WHERE auction_id=?",[job.auction_id]);await tx.query("UPDATE jarvis_office_auctions SET state='awarded' WHERE id=? AND state='award_pending'",[job.auction_id]);});transferred++;}catch{failed++;}
  return {failed,opened,closed,transferred};
 }
 return {service,process,eligible,authority};
}
