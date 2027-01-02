import {createHash,randomUUID} from 'node:crypto';
import {validUuid} from './game-link.mjs';
import {ensureBasicCurrentAccount} from './postbank-payroll-accounts.mjs';
import {REGISTRY_ACTOR} from './postbank-registry.mjs';

export const LOBBY_STARTING_MINOR=500000n;
export function lobbyBudgetId(uuid){
 if(!validUuid(uuid))throw Error('A verified Minecraft identity is required');
 const h=createHash('sha256').update('lobby-starting-budget-v1:'+uuid).digest('hex');
 return h.slice(0,8)+'-'+h.slice(8,12)+'-5'+h.slice(13,16)+'-a'+h.slice(17,20)+'-'+h.slice(20,32);
}
// Only the first-join provisioning callback calls this policy. No caller-chosen
// amount, source account or recipient account is admitted by the game endpoint.
export async function provisionLobbyStartingBank(bank,recipient,{clock=Date.now}={}){
 if(!validUuid(recipient?.id)||!validUuid(recipient?.uuid)||!recipient.username)throw Error('Verified first-join account required');
 return bank.transaction(async tx=>{
  const ready=await ensureBasicCurrentAccount(tx,recipient,{source:'lobby',now:clock()});
  const issuer=await tx.first("SELECT id FROM pb_accounts WHERE system_key='sys_bank_capital_issuer'");
  if(!issuer)throw Error('The starting-budget reserve is unavailable');
  const rows=await tx.query('SELECT a.*,c.entity_id,e.external_key,e.kind,e.active AS entity_active,p.state AS package_state FROM pb_accounts a LEFT JOIN pb_clients c ON c.client_number=a.client_number LEFT JOIN pb_entities e ON e.id=c.entity_id LEFT JOIN pb_packages p ON p.id=a.package_id WHERE a.id IN (?,?) ORDER BY a.id FOR UPDATE',[issuer.id,ready.accountId]);
  const source=rows.find(a=>String(a.id)===String(issuer.id)),target=rows.find(a=>String(a.id)===ready.accountId);
  if(!source||source.system_key!=='sys_bank_capital_issuer'||source.state!=='active'||source.type_code!=='979'||!target||target.system_key||target.state!=='active'||target.package_state!=='active'||target.kind!=='person'||target.external_key!==recipient.id||Number(target.entity_active)!==1||!['102','108'].includes(target.type_code))throw Error('The starting-budget account requires review');
  const id=lobbyBudgetId(recipient.uuid),receiptHash=amount=>createHash('sha256').update(JSON.stringify(['lobby-starting-budget-v1',recipient.uuid,recipient.id,String(source.id),String(target.id),String(amount)])).digest('hex'),fingerprint=receiptHash(LOBBY_STARTING_MINOR);
  const prior=await tx.first('SELECT * FROM pb_orders WHERE id=? FOR UPDATE',[id]);
  if(prior){
   const original=String(prior.amount_minor)==='100000'?100000n:LOBBY_STARTING_MINOR;
   if(prior.fingerprint!==receiptHash(original)||prior.state!=='posted'||prior.mode!=='grant'||String(prior.amount_minor)!==String(original)||String(prior.source_id)!==String(source.id)||String(prior.target_id)!==String(target.id))throw Error('The original starting-budget receipt requires review');
   const entries=await tx.query('SELECT account_id,amount_minor FROM pb_entries WHERE order_id=? ORDER BY account_id',[id]);
   if(entries.length!==2||!entries.some(e=>String(e.account_id)===String(source.id)&&BigInt(e.amount_minor)===-original)||!entries.some(e=>String(e.account_id)===String(target.id)&&BigInt(e.amount_minor)===original))throw Error('The starting-budget ledger requires review');
   return {accountId:ready.accountId,paymentId:id,replayed:true};
  }
  const debit=BigInt(source.balance_minor)-LOBBY_STARTING_MINOR,credit=BigInt(target.balance_minor)+LOBBY_STARTING_MINOR;
  // The existing capital issuer is the bank's issuance account. It may have a
  // negative reserve balance, using the same balanced grant policy as bank grants.
  if(debit< -9223372036854775808n||credit>9223372036854775807n)throw Error('Starting-budget balance limit reached');
  const now=clock();
  await tx.query("INSERT INTO pb_orders(id,actor_id,source_id,target_id,fingerprint,amount_minor,memo,mode,state,created_at,posted_at) VALUES(?,?,?,?,?,?,?,'grant','posted',?,?)",[id,REGISTRY_ACTOR,source.id,target.id,fingerprint,String(LOBBY_STARTING_MINOR),'Lobby starting budget · 5000 DM',now,now]);
  await tx.query('UPDATE pb_accounts SET balance_minor=? WHERE id=?',[String(debit),source.id]);
  await tx.query('UPDATE pb_accounts SET balance_minor=? WHERE id=?',[String(credit),target.id]);
  for(const [a,amount,balance] of [[source,-LOBBY_STARTING_MINOR,debit],[target,LOBBY_STARTING_MINOR,credit]])await tx.query('INSERT INTO pb_entries(order_id,account_id,amount_minor,balance_after_minor,created_at) VALUES(?,?,?,?,?)',[id,a.id,String(amount),String(balance),now]);
  await tx.query('INSERT INTO pb_audit(id,actor_id,action,entity_id,details,created_at) VALUES(?,?,?,?,?,?)',[randomUUID(),REGISTRY_ACTOR,'lobby_starting_budget',ready.entityId,JSON.stringify({paymentId:id,uuid:recipient.uuid,accountId:recipient.id,amountDM:'5000.00',policy:'lobby-starting-budget-v1'}),now]);
  return {accountId:ready.accountId,paymentId:id,replayed:false};
 });
}
