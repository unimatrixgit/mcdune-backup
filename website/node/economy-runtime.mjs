import {createEconomyOperations} from './economy-operations.mjs';
import {createEconomyLoanSettlement} from './economy-loan-settlement.mjs';
import {createEconomyReset} from './economy-reset.mjs';
import {createFederalReserve,readFederalReserve,federalDay} from './federal-reserve.mjs';
import {createEconomicSnapshots} from './jarvis-economic-snapshots.mjs';
import {OFFICIAL_ACCOUNT} from './official-account.mjs';
import {STAFF_OFFICE_ACCOUNT_ID} from './organisation-keys.mjs';
export const ECONOMY_EPOCH='s1-economy-20261124';
export function createEconomyRuntime(central,bank,keys,{allowReset=false,allowLoanSettlement=false,epoch=ECONOMY_EPOCH,clock=Date.now}={}){
 const owner=async tx=>{const db=tx||central;const row=db.first?await db.first("SELECT id FROM site_accounts WHERE id=? AND username='unimatrix999' AND password_hash NOT LIKE '!%'",[OFFICIAL_ACCOUNT.ownerId]):await db.prepare("SELECT id FROM site_accounts WHERE id=? AND username='unimatrix999' AND password_hash NOT LIKE '!%'").bind(OFFICIAL_ACCOUNT.ownerId).first();if(!row)throw Error('The authorised economy owner is unavailable');};
 const operate=createEconomyOperations(central,bank,keys,{clock,authorize:async(tx,manifest)=>{
  if(manifest.action==='economy.reset-balances'){if(!allowReset||manifest.fields.epoch!==epoch||manifest.fields.allAccounts!==true||manifest.fields.payroll!==false)throw Error('This reset is not authorised');await owner(tx);}
  else if(manifest.action==='economy.repay-loans'){if(!allowLoanSettlement||manifest.fields.epoch!==epoch||manifest.fields.payroll!==false||manifest.fields.retireSupport!==true)throw Error('This loan settlement is not authorised');await owner(tx);const fed=await readFederalReserve(bank);if(fed?.epoch!==epoch)throw Error('The authorised economic reset must precede this settlement');}
  else{const fed=await readFederalReserve(bank);if(!fed?.enabled||fed.epoch!==manifest.fields.epoch||manifest.fields.day!==federalDay(clock()))throw Error('The economic cycle is not current');}
 }});
 const recordSnapshot=async observation=>{
  const rows=await bank.query("SELECT key_id,receipt_json FROM pb_economy_operations WHERE action_id='economy.federal-cycle' ORDER BY created_at DESC LIMIT 8"),proof=rows.find(r=>JSON.parse(r.receipt_json).observation?.id===observation.id);
  if(!proof||JSON.stringify(JSON.parse(proof.receipt_json).observation)!==JSON.stringify(observation))throw Error('Sealed bank observation required');
  const snapshots=createEconomicSnapshots(central,keys,{clock,authorize:async(actor,tx)=>actor.id===STAFF_OFFICE_ACCOUNT_ID&&!!await tx.first('SELECT id FROM organisation_keys WHERE id=? AND used_at IS NOT NULL AND revoked_at IS NULL',[proof.key_id])});
  return snapshots.capture({id:STAFF_OFFICE_ACCOUNT_ID},observation);
 };
 return {repayLoans:createEconomyLoanSettlement(operate,{actorId:OFFICIAL_ACCOUNT.ownerId,epoch,clock}),reset:createEconomyReset(operate,{actorId:OFFICIAL_ACCOUNT.ownerId,epoch}),federal:createFederalReserve(bank,operate,{actorId:STAFF_OFFICE_ACCOUNT_ID,clock,recordSnapshot})};
}
