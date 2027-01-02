import {economyId,economyHash} from './economy-operations.mjs';
import {initialiseFederalReserve} from './federal-reserve.mjs';
const min=-9223372036854775808n,max=9223372036854775807n;
export function createEconomyReset(operate,{actorId,epoch='s1-economy-20261124'}={}){
 if(!actorId||!/^[-a-z0-9_]{1,64}$/.test(epoch))throw TypeError('Explicit authorised reset identity required');
 return ()=>operate({action:'economy.reset-balances',id:economyId(['balance-reset',epoch]),fields:{epoch,allAccounts:true,preserveOwners:true,preserveContracts:true,preserveHistory:true,enableFederalReserve:true,payroll:false},apply:async(tx,{now,keyId,id})=>{
  const accounts=await tx.query('SELECT id,system_key,balance_minor,reserved_minor,state FROM pb_accounts ORDER BY id FOR UPDATE');
  if(!accounts.length||accounts.length>10000||accounts.some(a=>BigInt(a.reserved_minor)!==0n))throw Error('Economic reset requires reconciled account reservations');
  const pending=await tx.first("SELECT id FROM pb_orders WHERE state NOT IN ('posted','failed','cancelled','rejected') AND NOT(mode='claimref' AND state='included') LIMIT 1 FOR UPDATE");if(pending)throw Error('A pending payment must finish before the economic reset');
  if(accounts.reduce((sum,a)=>sum+BigInt(a.balance_minor),0n)!==0n)throw Error('The ledger is not balanced; refusing an unbalanced reset');
  const issuer=accounts.find(a=>a.system_key==='sys_bank_capital_issuer');if(!issuer)throw Error('Federal Reserve ledger account unavailable');
  const before=accounts.map(a=>({id:String(a.id),balanceMinor:String(a.balance_minor)})),startEntries=await tx.first('SELECT COUNT(*) n FROM pb_entries');let issuerBalance=BigInt(issuer.balance_minor),movements=0;
  // Return positive balances first, then clear negative issuer balances. Every
  // reset movement has exactly two ledger legs; no posted history is erased.
  const targets=accounts.filter(a=>String(a.id)!==String(issuer.id)&&BigInt(a.balance_minor)!==0n).sort((a,b)=>Number(BigInt(b.balance_minor)>0n)-Number(BigInt(a.balance_minor)>0n));
  for(const account of targets){
   const balance=BigInt(account.balance_minor),amount=balance>0n?balance:-balance;if(amount>max)throw Error('Reset movement exceeds ledger limit');
   issuerBalance+=balance;if(issuerBalance<min||issuerBalance>max)throw Error('Reset issuer balance exceeds ledger range');
   const from=balance>0n?account:issuer,to=balance>0n?issuer:account,orderId=economyId([id,'account',String(account.id)]),fingerprint=economyHash([keyId,orderId,String(amount)]);
   await tx.query("INSERT INTO pb_orders(id,actor_id,source_id,target_id,fingerprint,amount_minor,memo,mode,state,created_at,posted_at) VALUES(?,?,?,?,?,?,?,'reset','posted',?,?)",[orderId,actorId,from.id,to.id,fingerprint,String(amount),'Economic reset · '+epoch,now,now]);
   await tx.query('UPDATE pb_accounts SET balance_minor=0 WHERE id=?',[account.id]);await tx.query('UPDATE pb_accounts SET balance_minor=? WHERE id=?',[String(issuerBalance),issuer.id]);
   for(const [a,change,after]of [[account,-balance,0n],[issuer,balance,issuerBalance]])await tx.query('INSERT INTO pb_entries(order_id,account_id,amount_minor,balance_after_minor,created_at) VALUES(?,?,?,?,?)',[orderId,a.id,String(change),String(after),now]);movements++;
  }
  if(issuerBalance!==0n||await tx.first('SELECT id FROM pb_accounts WHERE balance_minor<>0 OR reserved_minor<>0 LIMIT 1'))throw Error('Economic reset did not reach zero');
  await initialiseFederalReserve(tx,{epoch,resetAt:now,actor:actorId});
  const receipt={resetId:id,keyId,epoch,resetAt:now,accounts:accounts.length,changedAccounts:before.filter(a=>a.balanceMinor!=='0').length,movements,ledgerEntriesBefore:Number(startEntries.n),beforeHash:economyHash(before),beforeBalances:before,allBalancesZero:true,federalReserve:'enabled-awaiting-payroll',payrollExecuted:false};
  await tx.query('INSERT INTO pb_audit(id,actor_id,action,entity_id,details,created_at) VALUES(?,?,?,NULL,?,?)',[id,actorId,'economy_balances_reset',JSON.stringify(receipt),now]);return receipt;
 }});
}
