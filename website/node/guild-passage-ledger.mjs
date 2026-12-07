import {PostbankPayments} from './postbank-payments.mjs';
import {BankError} from './postbank-service.mjs';
import {canDebitAccount} from './postbank-authorisations.mjs';
import {ordinaryPaymentAccount} from './postbank-recipient-policy.mjs';
import {creditID} from './postbank-credit-ledger.mjs';
import {postPayrollIssue} from './postbank-payroll-issuer.mjs';
const accountSQL=`SELECT a.*,c.entity_id,e.external_key,e.active entity_active,p.state package_state FROM pb_accounts a LEFT JOIN pb_clients c ON c.client_number=a.client_number LEFT JOIN pb_entities e ON e.id=c.entity_id LEFT JOIN pb_packages p ON p.id=a.package_id`;
const fail=(message,status=409)=>{throw new BankError(message,status);};
// Shared by ordinary Guild, Esmar and owned-home routes. One reservation and ledger.
export function createGuildPassageLedger(bank,{authority,clock=Date.now,subsidies=null}){
 const payments=new PostbankPayments(bank,authority,{clock});
 async function funds(tx,user,amount,lock=false,authorise=authority){const context=await authorise(user,{bank:tx});return(await tx.query(accountSQL+" WHERE e.kind='person' AND e.external_key=? AND a.system_key IS NULL ORDER BY a.id"+(lock?' FOR UPDATE':''),[user.id])).find(a=>ordinaryPaymentAccount(a)&&canDebitAccount(context,a.entity_id,a.id)&&BigInt(a.balance_minor)-BigInt(a.reserved_minor)>=BigInt(amount));}
 async function release(tx,r){if(r.state!=='pending')return;const a=await tx.first('SELECT id,reserved_minor FROM pb_accounts WHERE id=? FOR UPDATE',[r.source_id]);if(!a||BigInt(a.reserved_minor)<BigInt(r.fare_minor))throw Error('Guild reservation requires reconciliation');await tx.query('UPDATE pb_accounts SET reserved_minor=reserved_minor-? WHERE id=?',[r.fare_minor,r.source_id]);if(subsidies)await subsidies.release(tx,r.id);await tx.query("UPDATE pb_guild_passages SET state='expired' WHERE id=?",[r.id]);r.state='expired';}
 async function reserve(tx,input,user,{price,fingerprint,destination,expiresAt,permitKey=null,offer=null,authorise=authority}){
  // A zero fare (race world, Lobby, decree) reserves nothing and never touches a personal account.
  const free=BigInt(price)===0n,source=free?await tx.first("SELECT * FROM pb_accounts WHERE system_key='sys_game_treasury' FOR UPDATE"):await funds(tx,user,price,true,authorise);if(!source)fail(free?'The Guild receiving account is unavailable.':'Not enough available Dunemarks in your central personal bank account.',free?503:409);
  if(await tx.first("SELECT id FROM pb_guild_passages WHERE minecraft_uuid=? AND state='pending' FOR UPDATE",[input.uuid]))fail('Your previous passage is still awaiting arrival.');
  const target=await tx.first("SELECT * FROM pb_accounts WHERE system_key='sys_game_treasury' FOR UPDATE");if(!target||target.state!=='active')fail('The Guild receiving account is unavailable.',503);
  const r={id:input.requestId,actor_id:user.id,minecraft_uuid:input.uuid,house_key:input.keyId,house_version:input.version,destination,fare_minor:price,source_id:source.id,target_id:target.id,fingerprint,state:'pending',created_at:clock(),expires_at:expiresAt};
  if(!free)await tx.query('UPDATE pb_accounts SET reserved_minor=reserved_minor+? WHERE id=?',[price,source.id]);
  await tx.query('INSERT INTO pb_guild_passages(id,actor_id,minecraft_uuid,house_key,house_version,destination,fare_minor,source_id,target_id,fingerprint,state,created_at,expires_at) VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?)',Object.values(r));
  if(permitKey)await tx.query('INSERT INTO pb_smuggler_passages(id,permit_key) VALUES(?,?)',[r.id,permitKey]);if(offer)await subsidies.reserve(tx,r.id,offer);return r;
 }
 async function settle(tx,r,user,smuggler=false,authorise=authority){
  if(BigInt(r.fare_minor)===0n){r.state='arrived';r.arrived_at=clock();await tx.query("UPDATE pb_guild_passages SET state='arrived',arrived_at=? WHERE id=?",[r.arrived_at,r.id]);return r;}
  const accounts=await tx.query(accountSQL+' WHERE a.id IN (?,?) ORDER BY a.id FOR UPDATE',[r.source_id,r.target_id]),source=accounts.find(a=>String(a.id)===String(r.source_id)),target=accounts.find(a=>String(a.id)===String(r.target_id));
  if(!ordinaryPaymentAccount(source)||!target||target.system_key!=='sys_game_treasury'||target.state!=='active'||BigInt(source.reserved_minor)<BigInt(r.fare_minor))fail('The passage payment needs review.');
  if(!canDebitAccount(await authorise(user,{bank:tx}),source.entity_id,source.id))fail('Your bank account authority changed.',403);
  await tx.query("INSERT INTO pb_orders(id,actor_id,source_id,target_id,fingerprint,amount_minor,memo,mode,state,created_at) VALUES(?,?,?,?,?,?,?,'guild','queued',?)",[r.id,user.id,r.source_id,r.target_id,r.fingerprint,r.fare_minor,(smuggler?'Smuggler passage · ':'Spacing Guild passage · ')+r.destination,clock()]);
  await payments.post(tx,{id:r.id,actor_id:user.id,amount_minor:String(r.fare_minor)},source,target,true);if(subsidies)await subsidies.settle(tx,r.id,r.target_id);
  r.state='arrived';r.arrived_at=clock();await tx.query("UPDATE pb_guild_passages SET state='arrived',arrived_at=? WHERE id=?",[r.arrived_at,r.id]);return r;
 }
 // Pays a verified travel bounty using the existing fixed P&O issuance path.
 async function payout(tx,{id,hunter,amountMinor,memo}){
  const amount=BigInt(amountMinor);if(amount<1n||amount>2500000n)fail('Invalid bounty amount.',400);
  const source=(await tx.query(accountSQL+" WHERE a.system_key='sys_payroll_po' FOR UPDATE"))[0];if(!source||source.type_code!=='979'||source.state!=='active')fail('The P&O issuer is unavailable.',503);
  const target=(await tx.query(accountSQL+" WHERE e.kind='person' AND e.external_key=? AND a.system_key IS NULL ORDER BY a.id FOR UPDATE",[hunter.id])).find(ordinaryPaymentAccount);if(!target)fail('The hunter needs an active central bank account to receive a bounty.');
  const orderId=creditID('travel-bounty:'+id),fingerprint=(await import('node:crypto')).createHash('sha256').update(JSON.stringify(['travel-bounty',id,hunter.id,String(amount),String(target.id)])).digest('hex');
  await tx.query("INSERT INTO pb_orders(id,actor_id,source_id,target_id,fingerprint,amount_minor,memo,mode,state,created_at) VALUES(?,?,?,?,?,?,?,'guild','queued',?)",[orderId,hunter.id,source.id,target.id,fingerprint,String(amount),memo.slice(0,140),clock()]);
  await postPayrollIssue(tx,{id:orderId,actor_id:hunter.id,amount_minor:String(amount)},source,target,{now:clock()});
 }
 return {funds,release,reserve,settle,payout};
}
