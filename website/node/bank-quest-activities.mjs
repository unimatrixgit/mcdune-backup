import {createPersonalActivityEvents} from './personal-activity-events.mjs';

// A menu click, pending order, own transfer or legacy wallet is not a purchase.
// Read the existing committed central order; reuse its immutable ID as evidence.
export const verifiedExchangePurchases=`SELECT o.id,o.actor_id,o.posted_at FROM pb_orders o
 JOIN pb_accounts a ON a.id=o.source_id JOIN pb_clients c ON c.client_number=a.client_number
 JOIN pb_entities e ON e.id=c.entity_id JOIN pb_accounts target ON target.id=o.target_id
 WHERE e.kind='person' AND e.external_key=? AND o.actor_id=? AND o.state='posted'
 AND o.mode='exchange' AND NOT EXISTS(SELECT 1 FROM pb_exchange_levies levy WHERE levy.payment_id=o.id) AND o.source_id<>o.target_id AND target.client_number<>a.client_number
 AND o.posted_at>=? AND o.posted_at<?`;
export async function bankQuestIncome(bank,accountId,startsAt,now){
 const rows=await bank.query(`SELECT COUNT(CASE WHEN o.mode='payroll' THEN 1 END) wages,COALESCE(SUM(o.amount_minor),0) earned
 FROM pb_orders o JOIN pb_accounts a ON a.id=o.target_id JOIN pb_clients c ON c.client_number=a.client_number
 JOIN pb_entities e ON e.id=c.entity_id JOIN pb_accounts source ON source.id=o.source_id
 WHERE e.kind='person' AND e.external_key=? AND o.state='posted' AND (o.mode IN ('payroll','exchange','standard','instant') OR (o.mode='system' AND source.system_key='sys_payroll_po' AND EXISTS(SELECT 1 FROM pb_organisation_quest_rewards qr WHERE qr.order_id=o.id AND qr.key_id=o.id AND qr.target_id=o.target_id)) OR (o.mode='spice' AND source.system_key='sys_payroll_po') OR (o.mode='system' AND source.system_key='sys_web_treasury' AND (o.memo=CONCAT('Reputation reward ',o.id) OR o.memo=CONCAT('Quest reward ',o.id))))
 AND o.amount_minor>0 AND o.source_id<>o.target_id AND (source.client_number IS NULL OR source.client_number<>a.client_number)
 AND o.posted_at>=? AND o.posted_at<=?`,[accountId,startsAt,now]);
 const value={wages:Number(rows[0]?.wages||0),earned:Number(rows[0]?.earned||0)};
 if(!Object.values(value).every(n=>Number.isSafeInteger(n)&&n>=0))throw Error('Earned DM exceeds the verified quest counter bound');return value;
}
export function createBankQuestActivities(central,bank,keys,{clock=Date.now}={}){
 const producer={};
 const events=createPersonalActivityEvents(central,keys,{clock,authorizeProducer:async(actor,p)=>{
  if(actor!==producer||p.metric!=='shop-purchase'||p.quantity!==1||p.reference!=='bank-exchange:'+p.eventId)return false;
  const rows=await bank.query(verifiedExchangePurchases+' AND o.id=?',[p.accountId,p.accountId,p.occurredAt,p.occurredAt+1,p.eventId]);return rows.length===1;
 }});
 return async function collect(actor,season){
  const links=await central.query('SELECT minecraft_uuid FROM site_game_links WHERE user_id=?',[actor.id]);if(links.length!==1)return {pendingMetrics:['shop-purchase']};
  // The first real purchase is sufficient for this objective. Do not scan a
  // player's entire trading history each time their journal is opened.
  const rows=await bank.query(verifiedExchangePurchases+' ORDER BY o.posted_at,o.id LIMIT 1',[actor.id,actor.id,Number(season.starts_at),clock()+1]);
  for(const r of rows)await events.record(producer,{eventId:r.id,accountId:actor.id,minecraftUuid:links[0].minecraft_uuid.toLowerCase(),seasonId:season.season_id,metric:'shop-purchase',quantity:1,occurredAt:Number(r.posted_at),reference:'bank-exchange:'+r.id});
  return {pendingMetrics:rows.length?[]:['shop-purchase']};
 };
}

const verifiedBankDeposits = `SELECT id,created_at FROM ria_cash_redemptions
 WHERE owner_id=? AND player_uuid=? AND mode='bank' AND state='redeemed'
 AND CAST(amount_minor AS DECIMAL(20,0))>0 AND created_at>=? AND created_at<?`;

export function createBankDepositQuestActivity(central,bank,keys,{clock=Date.now}={}){
 const producer={};
 const events=createPersonalActivityEvents(central,keys,{clock,authorizeProducer:async(actor,p)=>{
  if(actor!==producer||p.metric!=='bank-deposit'||p.quantity!==1||p.reference!=='bank-deposit:'+p.eventId)return false;
  const rows=await bank.query(verifiedBankDeposits+' AND id=?',[p.accountId,p.minecraftUuid,p.occurredAt,p.occurredAt+1,p.eventId]);
  return rows.length===1;
 }});
 return async function collect(actor,season){
  const links=await central.query('SELECT minecraft_uuid FROM site_game_links WHERE user_id=?',[actor.id]);
  if(links.length!==1)return {pendingMetrics:['bank-deposit']};
  const minecraftUuid=links[0].minecraft_uuid.toLowerCase();
  // This receipt and its Postbank credit are committed in the same transaction.
  const rows=await bank.query(verifiedBankDeposits+' ORDER BY created_at,id LIMIT 1',[actor.id,minecraftUuid,Number(season.starts_at),clock()+1]);
  const receipt=rows[0];
  if(!receipt)return {pendingMetrics:['bank-deposit']};
  await events.record(producer,{eventId:receipt.id,accountId:actor.id,minecraftUuid,seasonId:season.season_id,
   metric:'bank-deposit',quantity:1,occurredAt:Number(receipt.created_at),reference:'bank-deposit:'+receipt.id});
  return {pendingMetrics:[]};
 };
}
