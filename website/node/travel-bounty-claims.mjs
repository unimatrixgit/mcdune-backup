import {createHash} from 'node:crypto';
import {BankError} from './postbank-service.mjs';
import {validUuid} from './game-link.mjs';

export const TRAVEL_BOUNTY_CLAIM_SCHEMA="CREATE TABLE IF NOT EXISTS pb_travel_bounty_claims(id CHAR(36) PRIMARY KEY,fingerprint CHAR(64) NOT NULL,actor_id CHAR(36) NOT NULL,killer_uuid CHAR(36) NOT NULL,victim_uuid CHAR(36) NOT NULL,server VARCHAR(32) NOT NULL,bounty_id CHAR(36) NULL,amount_minor BIGINT NOT NULL,state VARCHAR(16) NOT NULL,created_at BIGINT NOT NULL) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4";
const worlds=new Set(['arrakis','caladan','giedi_prime','kaitain','sigma_draconis_iv']);
const fail=(message,status=409)=>{throw new BankError(message,status);};

// Native death reports retain one reference, including when there was no bounty.
// A retry cannot change its victim/world or claim a bounty created after that kill.
export function createTravelBountyClaims(bank,{resolve,clock,payout,enabled}){
 return async function bountyClaim({killer,victim,requestId,server}){
  if(!enabled())return{ok:true,claimed:false,disabled:true};
  if(!validUuid(killer)||!validUuid(victim)||!validUuid(requestId)||!worlds.has(server))fail('Invalid travel bounty report.',400);
  const hunter=await resolve(killer);if(!hunter)fail('A linked account is required to claim a bounty.',403);
  const fingerprint=createHash('sha256').update(JSON.stringify([killer,victim,server])).digest('hex');
  return bank.transaction(async tx=>{
   const prior=await tx.first('SELECT * FROM pb_travel_bounty_claims WHERE id=? FOR UPDATE',[requestId]);
   if(prior){
    if(prior.actor_id!==hunter.id||prior.fingerprint!==fingerprint)fail('This kill reference was already used.');
    if(prior.state==='no_bounty')return{ok:true,claimed:false,replayed:true};
    const bounty=await tx.first('SELECT * FROM pb_travel_bounties WHERE id=?',[prior.bounty_id]);
    if(prior.state!=='paid'||!bounty||bounty.state!=='claimed'||bounty.claim_request!==requestId||bounty.claimed_by!==hunter.id||bounty.world!==server||bounty.minecraft_uuid!==victim||Number(bounty.amount_minor)!==Number(prior.amount_minor))fail('This bounty receipt requires review.');
    return{ok:true,claimed:true,replayed:true,amountMinor:Number(prior.amount_minor),traveller:bounty.traveller,world:bounty.world};
   }
   const bounty=killer===victim?null:await tx.first("SELECT * FROM pb_travel_bounties WHERE minecraft_uuid=? AND world=? AND state='open' AND actor_id<>? ORDER BY created_at,id LIMIT 1 FOR UPDATE",[victim,server,hunter.id]);
   if(!bounty){
    await tx.query("INSERT INTO pb_travel_bounty_claims(id,fingerprint,actor_id,killer_uuid,victim_uuid,server,bounty_id,amount_minor,state,created_at) VALUES(?,?,?,?,?,?,NULL,0,'no_bounty',?)",[requestId,fingerprint,hunter.id,killer,victim,server,clock()]);
    return{ok:true,claimed:false};
   }
   await payout(tx,{id:bounty.id,hunter,amountMinor:bounty.amount_minor,memo:'Travel bounty · '+bounty.traveller});
   await tx.query("UPDATE pb_travel_bounties SET state='claimed',claimed_by=?,claimed_at=?,claim_request=? WHERE id=?",[hunter.id,clock(),requestId,bounty.id]);
   await tx.query("INSERT INTO pb_travel_bounty_claims(id,fingerprint,actor_id,killer_uuid,victim_uuid,server,bounty_id,amount_minor,state,created_at) VALUES(?,?,?,?,?,?,?,?,'paid',?)",[requestId,fingerprint,hunter.id,killer,victim,server,bounty.id,bounty.amount_minor,clock()]);
   return{ok:true,claimed:true,amountMinor:Number(bounty.amount_minor),traveller:bounty.traveller,world:bounty.world};
  });
 };
}
