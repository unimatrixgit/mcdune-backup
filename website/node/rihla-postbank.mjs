import {createHash} from 'node:crypto';
import {PostbankPayments} from './postbank-payments.mjs';
import {creditID} from './postbank-credit-ledger.mjs';
import {entityId} from './postbank-authority.mjs';
import {canDebitAccount} from './postbank-authorisations.mjs';
import {ordinaryPaymentAccount} from './postbank-recipient-policy.mjs';

const taxTreasury='sys_tax_treasury';
const systemActor=creditID('rihla:internal-fee-actor');

const cashAccounts=`SELECT a.*,c.entity_id,e.external_key,e.kind,e.active entity_active,p.state package_state
 FROM pb_accounts a LEFT JOIN pb_clients c ON c.client_number=a.client_number
 LEFT JOIN pb_entities e ON e.id=c.entity_id LEFT JOIN pb_packages p ON p.id=a.package_id`;
const available=account=>BigInt(account.balance_minor)-BigInt(account.reserved_minor);
const maxBalance=9223372036854775807n;

export function createRihlaPostbank(bank,{authority,backingSystemKey,clock=Date.now}){
 if(typeof authority!=='function'||typeof backingSystemKey!=='string'||!/^sys_rihla_[a-z0-9_]{1,24}$/.test(backingSystemKey))
  throw Error('Rihla cash withdrawals require Postbank authority and dedicated backing.');
 const payments=new PostbankPayments(bank,authority,{clock});
 const own=(account,actor,rights)=>account?.external_key===actor.id&&account.kind==='person'&&
  ordinaryPaymentAccount(account)&&canDebitAccount(rights,account.entity_id,account.id);
 const backing=account=>account?.system_key===backingSystemKey&&account.state==='active'&&
  account.type_code==='999'&&account.client_number===null&&account.package_id===null;
 const orderId=(purpose,requestId)=>creditID('rihla:'+purpose+':'+requestId);

 async function verifyConfiguration(){
  const rows=await bank.query('SELECT * FROM pb_accounts WHERE system_key IN (?,?)',[backingSystemKey,taxTreasury]);
  if(!rows.some(backing)||!rows.some(row=>row.system_key===taxTreasury&&row.state==='active'))
   throw Error('Active Rihla backing and tax treasury are required.');
 }

 async function balance(actor){
  const rights=await authority(actor,{bank});
  const rows=await bank.query(cashAccounts+" WHERE e.kind='person' AND e.external_key=? ORDER BY a.id",[actor.id]);
  const amount=rows.filter(row=>own(row,actor,rights))
   .reduce((largest,row)=>available(row)>largest?available(row):largest,0n);
  return String(amount);
 }

 async function reserve(tx,{actor,requestId,amount,fingerprint,purpose}){
  await tx.first('SELECT id FROM pb_entities WHERE id=? FOR UPDATE',[entityId('person',actor.id)]);
  const rows=await tx.query(cashAccounts+" WHERE (e.kind='person' AND e.external_key=?) OR a.system_key=? ORDER BY a.id FOR UPDATE",
   [actor.id,backingSystemKey]);
  const rights=await authority(actor,{bank:tx});
  const source=rows.find(row=>own(row,actor,rights)&&available(row)>=amount);
  const target=rows.find(backing);
  if(amount<=0n||!source)throw Error('An owned Postbank account needs enough available funds.');
  if(!target||BigInt(target.balance_minor)+amount>maxBalance)throw Error('Rihla cash backing is unavailable.');
  await tx.query(`INSERT INTO pb_orders(id,actor_id,source_id,target_id,fingerprint,amount_minor,memo,mode,state,created_at)
   VALUES(?,?,?,?,?,?,?,'rihla','queued',?)`,
   [orderId(purpose,requestId),actor.id,source.id,target.id,fingerprint,String(amount),purpose==="cash"?"Dunemark cash withdrawal":"Rihla transfer",clock()]);
  await tx.query('UPDATE pb_accounts SET reserved_minor=reserved_minor+? WHERE id=?',[String(amount),source.id]);
 }

 async function settle(tx,{actor,requestId,amount,fingerprint,aborted,purpose}){
  await tx.first('SELECT id FROM pb_entities WHERE id=? FOR UPDATE',[entityId('person',actor.id)]);
  const order=await tx.first('SELECT * FROM pb_orders WHERE id=? FOR UPDATE',[orderId(purpose,requestId)]);
  if(!order||order.actor_id!==actor.id||order.fingerprint!==fingerprint||order.mode!=='rihla'||
   order.state!=='queued'||BigInt(order.amount_minor)!==amount)
   throw Error('The Postbank withdrawal reservation is inconsistent.');
  const rows=await tx.query(cashAccounts+' WHERE a.id IN (?,?) ORDER BY a.id FOR UPDATE',[order.source_id,order.target_id]);
  const source=rows.find(row=>String(row.id)===String(order.source_id));
  const target=rows.find(row=>String(row.id)===String(order.target_id));
  if(!source||BigInt(source.reserved_minor)<amount||BigInt(source.balance_minor)<BigInt(source.reserved_minor))
   throw Error('The Postbank withdrawal reservation requires reconciliation.');
  if(aborted){
   await tx.query('UPDATE pb_accounts SET reserved_minor=reserved_minor-? WHERE id=?',[String(amount),source.id]);
   await tx.query("UPDATE pb_orders SET state='cancelled' WHERE id=?",[order.id]);
   return;
  }
  if(!backing(target))throw Error('Rihla cash backing is unavailable.');
  await payments.post(tx,order,source,target,true);
 }

 async function payFromBacking(tx,{actor,requestId,purpose,amount,fingerprint,fee=0n}){
  await tx.first('SELECT id FROM pb_entities WHERE id=? FOR UPDATE',[entityId('person',actor.id)]);
  const rows=await tx.query(cashAccounts+" WHERE (e.kind='person' AND e.external_key=?) OR a.system_key IN (?,?) ORDER BY a.id FOR UPDATE",
   [actor.id,backingSystemKey,taxTreasury]);
  const source=rows.find(backing);
  const rights=await authority(actor,{bank:tx});
  const target=rows.find(row=>own(row,actor,rights)&&BigInt(row.balance_minor)+amount<=maxBalance);
  const tax=rows.find(row=>row.system_key===taxTreasury&&row.state==='active');
  if(amount<=0n||fee<0n||!source||!target||available(source)<amount+fee||fee>0n&&!tax)
   throw Error('Owned Postbank destination or Rihla funds are unavailable.');
  const post=async(to,value,suffix,memo)=>{
   const id=orderId(purpose+suffix,requestId);
   await tx.query(`INSERT INTO pb_orders(id,actor_id,source_id,target_id,fingerprint,amount_minor,memo,mode,state,created_at)
    VALUES(?,?,?,?,?,?,?,'rihla','queued',?)`,[id,suffix==='-tax'?systemActor:actor.id,source.id,to.id,fingerprint,String(value),memo,clock()]);
   await payments.post(tx,{id,actor_id:suffix==='-tax'?systemActor:actor.id,amount_minor:String(value)},source,to,false);
   source.balance_minor=String(BigInt(source.balance_minor)-value);
  };
  await post(target,amount,'-credit',purpose==='voucher'?'Dunemark voucher redemption':'Rihla transfer');
  if(fee>0n)await post(tax,fee,'-tax','Rihla settlement fee');
 }

 return {verifyConfiguration,balance,reserve,settle,payFromBacking};
}
