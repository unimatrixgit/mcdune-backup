import {createHash} from 'node:crypto';
import {PostbankPayments} from './postbank-payments.mjs';
import {canDebitAccount} from './postbank-authorisations.mjs';
import {ordinaryPaymentAccount} from './postbank-recipient-policy.mjs';
import {BankError} from './postbank-service.mjs';
import {entityId} from './postbank-authority.mjs';
import {tradeTaxMinor} from '../control-panel/public/world-trade-policy.mjs';

const accounts=`SELECT a.*,c.entity_id,e.kind,e.external_key,e.active AS entity_active,p.state AS package_state
 FROM pb_accounts a JOIN pb_clients c ON c.client_number=a.client_number
 JOIN pb_entities e ON e.id=c.entity_id JOIN pb_packages p ON p.id=a.package_id`;
export const exchangeFingerprint=hold=>createHash('sha256').update(JSON.stringify([
 'game-exchange',String(hold.id),String(hold.buyer_uuid),String(hold.seller_uuid),String(hold.listing_id),
 Number(hold.quantity),String(hold.unit_minor),String(hold.payload_hash)
])).digest('hex');

// Commerce posts through the existing double-entry bank, never a Vault/game-wallet balance.
// The caller locks stock and writes its paid delivery in this same bank transaction.
export function createGameExchangePayments(bank,authority,{clock=Date.now}={}){
 const payments=bank?new PostbankPayments(bank,authority,{clock}):null;
 async function personal(store,userId){
  return (await store.query(accounts+" WHERE e.kind='person' AND e.external_key=? AND e.active=1 AND a.system_key IS NULL AND a.type_code IN ('102','103','104','108') ORDER BY a.id",[userId])).filter(ordinaryPaymentAccount);
 }
 return Object.freeze({
  async status(hold){
   if(!bank)return null;
   const row=await bank.first('SELECT actor_id,fingerprint,state FROM pb_orders WHERE id=?',[hold.id]);
   if(!row)return null;
   if(row.fingerprint!==exchangeFingerprint(hold))throw new BankError('Exchange payment reference conflict.',409);
   return row.state;
  },
  async canReceive(actor,store=bank){if(!store||!(await personal(store,actor.id)).length)throw new BankError('An active personal payment account is required to sell.',409);},
  async preflight(actor,seller,amount){
   if(!bank)throw new BankError('The central bank is unavailable.',503);
   const context=await authority(actor),source=await personal(bank,actor.id),target=await personal(bank,seller.id);
   if(!target.length)throw new BankError('The seller needs an active personal payment account.',409);
   if(!source.some(a=>canDebitAccount(context,a.entity_id,a.id)&&BigInt(a.balance_minor)-BigInt(a.reserved_minor)>=BigInt(amount)))throw new BankError('Insufficient available funds in an authorised personal payment account.',409);
  },
  async post(tx,actor,seller,hold,tax=null,incentive=null){
   if(!payments)throw new BankError('The central bank is unavailable.',503);
   const amount=BigInt(hold.unit_minor)*BigInt(hold.quantity),fingerprint=exchangeFingerprint(hold);
    const official=seller.treasurySystemKey==='sys_game_treasury';
    if(seller.treasurySystemKey&&!official)throw new BankError('The official receiving account requires review.',409);
    const treasury=official?await tx.first("SELECT * FROM pb_accounts WHERE system_key='sys_game_treasury'"):null;
    if(official&&(!treasury||treasury.state!=='active'||String(treasury.id)!==seller.treasuryAccountId||treasury.account_number!==seller.treasuryAccountNumber))throw new BankError('The sealed In-game Bank Treasury destination requires review. No payment was taken.',503);
    const candidates=await personal(tx,actor.id),recipients=official?[treasury]:await personal(tx,seller.id),taxMinor=tradeTaxMinor(amount,tax?.percent||0),houseId=taxMinor>0n?entityId('office','leader:'+tax.house):null;
    const houseCandidates=houseId?(await tx.query(accounts+' WHERE e.id=? AND a.system_key IS NULL ORDER BY a.id',[houseId])).filter(ordinaryPaymentAccount):[];
    if(houseId&&!houseCandidates.length)throw new BankError('The House levy account is unavailable. No payment was taken.',503);
    for(const id of [...new Set([...candidates,...recipients,...houseCandidates].map(a=>a.entity_id).filter(Boolean))].sort())await tx.first('SELECT id FROM pb_entities WHERE id=? FOR UPDATE',[id]);
    const previous=await tx.first('SELECT * FROM pb_orders WHERE id=? FOR UPDATE',[hold.id]);
    if(previous){if(previous.actor_id!==actor.id||previous.fingerprint!==fingerprint||previous.state!=='posted')throw new BankError('Exchange payment reference conflict.',409);return {replayed:true};}
    const ids=[...new Set([...candidates,...recipients,...houseCandidates].map(a=>String(a.id)))];
    if(!ids.length)throw new BankError('Active personal payment accounts are required.',409);
    const rows=await tx.query(accounts+' WHERE a.id IN ('+ids.map(()=>'?').join(',')+') ORDER BY a.id FOR UPDATE',ids);
    if(official){const locked=await tx.first('SELECT * FROM pb_accounts WHERE id=? FOR UPDATE',[treasury.id]);if(!locked||locked.system_key!=='sys_game_treasury'||locked.state!=='active')throw new BankError('The official receiving account changed. No payment was taken.',409);rows.push(locked);}
    const context=await authority(actor,{bank:tx});
    const source=rows.find(a=>a.external_key===actor.id&&ordinaryPaymentAccount(a)&&canDebitAccount(context,a.entity_id,a.id)&&BigInt(a.balance_minor)-BigInt(a.reserved_minor)>=amount);
    const target=rows.find(a=>(official?a.system_key==='sys_game_treasury'&&a.state==='active':a.external_key===seller.id&&ordinaryPaymentAccount(a))&&BigInt(a.balance_minor)+amount<=9223372036854775807n);
    if(!source||!target||String(source.id)===String(target.id))throw new BankError('Available funds or payment account authority changed.',409);
    const house=houseId?rows.find(a=>a.entity_id===houseId&&ordinaryPaymentAccount(a)&&BigInt(a.balance_minor)+taxMinor<=9223372036854775807n):null;
    if(houseId&&!house)throw new BankError('The House levy account changed. No payment was taken.',409);
    await tx.query("INSERT INTO pb_orders(id,actor_id,source_id,target_id,fingerprint,amount_minor,memo,mode,state,created_at) VALUES(?,?,?,?,?,?,?,'exchange','queued',?)",[hold.id,actor.id,source.id,target.id,fingerprint,amount.toString(),('Exchange · '+hold.display_name).slice(0,140),clock()]);
    await payments.post(tx,{id:hold.id,actor_id:actor.id,amount_minor:amount.toString()},source,target,false);
    let taxPayment=null;
    if(taxMinor>0n){
     const hex=createHash('sha256').update('exchange-levy:'+hold.id).digest('hex');taxPayment=hex.slice(0,8)+'-'+hex.slice(8,12)+'-5'+hex.slice(13,16)+'-a'+hex.slice(17,20)+'-'+hex.slice(20,32);
     const taxFingerprint=createHash('sha256').update(JSON.stringify([hold.id,tax.requestId,tax.world,tax.percent,houseId,String(house.id),taxMinor.toString()])).digest('hex');
     await tx.query("INSERT INTO pb_orders(id,actor_id,source_id,target_id,fingerprint,amount_minor,memo,mode,state,created_at) VALUES(?,?,?,?,?,?,?,'exchange','queued',?)",[taxPayment,seller.id,target.id,house.id,taxFingerprint,taxMinor.toString(),'House trade levy · '+tax.world,clock()]);
     await payments.post(tx,{id:taxPayment,actor_id:seller.id,amount_minor:taxMinor.toString()},{...target,balance_minor:(BigInt(target.balance_minor)+amount).toString()},house,false);
    }
    await tx.query('INSERT INTO pb_exchange_levies(purchase_id,payment_id,policy_request_id,origin_world,percent,gross_minor,tax_minor,net_minor,house_entity_id,target_id,created_at) VALUES(?,?,?,?,?,?,?,?,?,?,?)',[hold.id,taxPayment,tax?.requestId||null,tax?.world||null,tax?.percent||0,amount.toString(),taxMinor.toString(),(amount-taxMinor).toString(),houseId,house?.id||null,clock()]);
    const rebateMinor=incentive?await incentive.service.rebate(tx,{purchaseId:hold.id,buyerId:actor.id,sellerId:seller.id,buyerAccountId:source.id,originWorld:incentive.world,grossMinor:amount}):0;return {replayed:false,taxMinor:Number(taxMinor),sellerNetMinor:Number(amount-taxMinor),...(incentive?{rebateMinor}:{})};
  }
 });
}
