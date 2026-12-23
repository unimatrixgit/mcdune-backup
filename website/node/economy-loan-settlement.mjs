import {economyId,economyHash} from './economy-operations.mjs';
import {PostbankCreditEngine} from './postbank-credit-engine.mjs';
import {currentPayoff} from './postbank-credit-ledger.mjs';
import {money} from './postbank-catalogue.mjs';
// Temporary seasonal support is issued and retired within the same transaction.
// Only the fixed Reserve may go negative; customer funds are never consumed.
async function supportMovement(tx,{id,actor,source,target,amount,now,reference}){
 const issuer='sys_bank_capital_issuer',debit=BigInt(source.balance_minor)-amount,credit=BigInt(target.balance_minor)+amount;
 if(amount<=0n||String(source.id)===String(target.id)||[source,target].filter(a=>a.system_key===issuer).length!==1||source.state!=='active'||target.state!=='active'||debit< -9223372036854775808n||credit>9223372036854775807n||source.system_key!==issuer&&debit<BigInt(source.reserved_minor))throw Error('Seasonal credit support cannot be posted safely');
 await tx.query("INSERT INTO pb_orders(id,actor_id,source_id,target_id,fingerprint,amount_minor,memo,mode,state,created_at,posted_at) VALUES(?,?,?,?,?,?,?,'reset','posted',?,?)",[id,actor,source.id,target.id,economyHash([id,String(amount)]),String(amount),reference,now,now]);
 for(const [a,change,after]of [[source,-amount,debit],[target,amount,credit]]){await tx.query('UPDATE pb_accounts SET balance_minor=? WHERE id=?',[String(after),a.id]);await tx.query('INSERT INTO pb_entries(order_id,account_id,amount_minor,balance_after_minor,created_at) VALUES(?,?,?,?,?)',[id,a.id,String(change),String(after),now]);a.balance_minor=String(after);}
}
export function createEconomyLoanSettlement(operate,{actorId,epoch,clock=Date.now}){
 return ()=>operate({action:'economy.repay-loans',id:economyId(['legacy-loan-settlement',epoch]),fields:{epoch,allExistingLoans:true,retainHistory:true,payroll:false,retireSupport:true},apply:async(tx,{id,keyId,now})=>{
  const meta=await tx.query("SELECT entity_id,client_number FROM pb_credit_loans WHERE state IN ('active','arrears','submitted','approved_pending','offered','payout_queued') ORDER BY entity_id,client_number");
  for(const entity of [...new Set(meta.map(l=>l.entity_id))].sort())await tx.first('SELECT id FROM pb_entities WHERE id=? FOR UPDATE',[entity]);
  for(const client of [...new Set(meta.map(l=>String(l.client_number)))].sort())await tx.first('SELECT client_number FROM pb_clients WHERE client_number=? FOR UPDATE',[client]);
  const loans=await tx.query("SELECT * FROM pb_credit_loans WHERE state IN ('active','arrears','submitted','approved_pending','offered','payout_queued') ORDER BY id FOR UPDATE");
  if(loans.length>1000||loans.some(l=>!['active','arrears'].includes(l.state)||BigInt(l.collateral_minor)!==0n||BigInt(l.treasury_hold_minor)!==0n||BigInt(l.borrower_hold_minor)!==0n))throw Error('Pending offers or pledged collateral require reconciliation before seasonal loan settlement');
  if(await tx.first("SELECT id FROM pb_credit_actions WHERE state='queued' LIMIT 1 FOR UPDATE"))throw Error('Queued repayments must finish before seasonal settlement');
  const accounts=await tx.query('SELECT * FROM pb_accounts ORDER BY id FOR UPDATE'),before=accounts.map(a=>[String(a.id),String(a.balance_minor),String(a.reserved_minor)]),issuer=accounts.find(a=>a.system_key==='sys_bank_capital_issuer');
  if(!issuer)throw Error('The Federal Reserve issuer is unavailable');
  const engine=new PostbankCreditEngine(null,null,null,{clock:()=>now}),settled=[];
  for(const loan of loans){
   const a=await engine.accounts(tx,loan),payoff=await currentPayoff(tx,loan,now);if(payoff.total<=0n)throw Error('An active loan has no valid payoff');
   await supportMovement(tx,{id:economyId([id,loan.id,'support']),actor:actorId,source:issuer,target:a.current,amount:payoff.total,now,reference:'Economic reset · temporary loan settlement support'});
   const result=await engine.applyRepayment(tx,loan,a,payoff.total,id+':'+loan.id,actorId,{valueAt:now});if(!result.settled)throw Error('Loan settlement did not close the contract');
   await supportMovement(tx,{id:economyId([id,loan.id,'retire']),actor:actorId,source:a.bank,target:issuer,amount:payoff.total,now,reference:'Economic reset · retire loan settlement support'});
   await engine.event(tx,loan,economyId([id,loan.id,'authority']),actorId,'seasonal_loan_settlement',{keyId,epoch,principal:money(payoff.principal),earnedInterest:money(payoff.interest),total:money(payoff.total)});
   settled.push({loanId:loan.id,principal:money(payoff.principal),earnedInterest:money(payoff.interest),total:money(payoff.total),state:'repaid'});
  }
  const after=(await tx.query('SELECT id,balance_minor,reserved_minor FROM pb_accounts ORDER BY id')).map(a=>[String(a.id),String(a.balance_minor),String(a.reserved_minor)]);
  if(JSON.stringify(before)!==JSON.stringify(after))throw Error('Seasonal repayment changed an existing account balance');
  return {id,keyId,epoch,settledAt:now,loans:settled,settled:loans.length,accountBalancesPreserved:true,payrollExecuted:false};
 }});
}
