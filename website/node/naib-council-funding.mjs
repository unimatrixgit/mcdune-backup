import {createHash} from 'node:crypto';
import {JarvisError} from './jarvis-listings.mjs';
import {boardReadStore} from './board-deed-source.mjs';
import {atomicBankAccess} from './atomic-bank-access.mjs';
import {entityId,createPostbankAuthority} from './postbank-authority.mjs';
import {ordinaryPaymentAccount} from './postbank-recipient-policy.mjs';
import {canDebitAccount} from './postbank-authorisations.mjs';
import {readClanDeed} from './clan-deeds.mjs';
import {currentNaib} from './naib-membership.mjs';
import {PostbankPayments} from './postbank-payments.mjs';
import {STAFF_OFFICE_ACCOUNT_ID} from './organisation-keys.mjs';
import {polProgressionStore} from './progression-pol.mjs';
import {readActiveXPSeason,lockXPAccount,saveXPAccount} from './progression-xp-store.mjs';
import {creditXP} from './progression-xp-ledger.mjs';
import {levelForXP,xpAtLevel} from './progression-definitions.mjs';
import {NAIB_COUNCIL_DECISION as POLICY,NAIB_COUNCIL_DECISIONS,naibProposal} from '../control-panel/public/naib-council-policy.mjs';
const fail=(message,status=409)=>{throw new JarvisError(message,status);};
const accountsSQL='SELECT a.*,c.entity_id,e.active entity_active,p.state package_state FROM pb_accounts a JOIN pb_clients c ON c.client_number=a.client_number JOIN pb_entities e ON e.id=c.entity_id JOIN pb_packages p ON p.id=a.package_id';
export function createNaibCouncilFunding(raw,bank,keys,{clock=Date.now,authority=null,verifyStorage}={}){
 if(typeof raw?.query!=='function')return{ready:async()=>fail('Council banking unavailable.',503),context:async()=>({...POLICY,required:true,available:false,canExecute:false,accounts:[],levelNow:0}),charge:async()=>fail('Council banking unavailable.',503)};
 const db=boardReadStore(raw,raw),banking=atomicBankAccess(db,bank,{verifyStorage,centralTables:['jarvis_naib_petitions','jarvis_political_agreement_replies','political_office_terms','political_office_charters','jarvis_council_dossiers','jarvis_council_events','jarvis_council_proposal_locks','site_clans','site_clan_deeds','site_clan_charters','site_clan_members','site_game_links','site_accounts','organisation_keys','organisation_key_events','codex_instance_editions','jarvis_pol_progression_seasons','jarvis_pol_progression_accounts','jarvis_pol_progression_history','jarvis_pol_progression_outbox']});
 async function sources(tx,actor,seat){const r=boardReadStore(tx,db),deed=await readClanDeed(r,seat.clan_id);if(deed.owner?.id!==actor.id)fail('Current independent sietch ownership required.',403);const funding=entityId(deed.kind==='basic'?'person':'clan',deed.kind==='basic'?actor.id:seat.clan_id),b=banking.view(r),rights=await(authority||createPostbankAuthority(r,{bank:b,clock}))(actor,{bank:b});return(await b.query(accountsSQL+' WHERE c.entity_id=? AND a.system_key IS NULL ORDER BY a.id',[funding])).filter(a=>ordinaryPaymentAccount(a)&&canDebitAccount(rights,a.entity_id,a.id));}
 async function context(actor,seat){try{await banking.ready();if(!keys||!seat)throw Error('Council funding unavailable');const now=clock(),pol=polProgressionStore(db),season=await readActiveXPSeason(pol,now),row=await pol.first('SELECT effective_xp FROM jarvis_progression_accounts WHERE account_id=?',[actor.id]),levelNow=levelForXP(Number(row?.effective_xp||0),{base:Number(season.curve_base),cap:Number(season.level_cap)||null}),accounts=(await sources(db,actor,seat)).map(a=>({id:String(a.id),name:a.display_name,number:a.account_number,availableMinor:String(BigInt(a.balance_minor)-BigInt(a.reserved_minor))}));return{policies:NAIB_COUNCIL_DECISIONS.filter(d=>!d.claimOnly).map(d=>({...d,canExecute:levelNow>=d.level&&accounts.some(a=>BigInt(a.availableMinor)>=BigInt(d.feeMinor))})),...POLICY,required:true,available:true,canExecute:levelNow>=POLICY.level&&accounts.some(a=>BigInt(a.availableMinor)>=BigInt(POLICY.feeMinor)),accounts,levelNow};}catch{return{...POLICY,required:true,available:false,canExecute:false,accounts:[],levelNow:0};}}
 async function charge(original,{actor,seat,sourceAccount,requestId,dossierId,kind='decision',now=clock()}){
  const policy=naibProposal(kind);if(!policy)fail('Registered Council policy required.',400);
  if(!keys||typeof sourceAccount!=='string'||!/^\d{1,12}$/.test(sourceAccount))fail('Choose an authorised sietch funding account.',400);const tx=boardReadStore(original,db),current=await currentNaib(tx,actor.id,{lock:true});if(current?.clan_id!==seat.clan_id)fail('Current independent sietch ownership required.',403);
  const b=banking.view(tx),taxMeta=await b.first("SELECT id FROM pb_accounts WHERE system_key='sys_tax_treasury'");if(!taxMeta)fail('Council Tax treasury unavailable.',503);await b.query('SELECT id FROM pb_accounts WHERE id IN (?,?) ORDER BY id FOR UPDATE',[sourceAccount,taxMeta.id]);
  const source=(await sources(tx,actor,seat)).find(a=>String(a.id)===sourceAccount),tax=await b.first('SELECT * FROM pb_accounts WHERE id=?',[taxMeta.id]),amount=BigInt(policy.feeMinor);if(!source||!tax||tax.state!=='active'||BigInt(source.balance_minor)-BigInt(source.reserved_minor)<amount||BigInt(tax.balance_minor)+amount>9223372036854775807n)fail('Insufficient authorised sietch funds or unavailable treasury.');
  const pol=polProgressionStore(tx),season=await readActiveXPSeason(pol,now),state=await lockXPAccount(pol,actor.id,now);if(levelForXP(state.effectiveXP,{base:Number(season.curve_base),cap:Number(season.level_cap)||null})<policy.level)fail('Reputation level '+policy.level+' is required.',403);
  let receipt;await keys.issue({accountId:STAFF_OFFICE_ACCOUNT_ID,keyType:'entity-state',scopeId:'state:naib-council:'+requestId,transactionStore:tx,authorize:async(_,{keyId})=>{const fingerprint=createHash('sha256').update(JSON.stringify([actor.id,seat.clan_id,sourceAccount,requestId,dossierId])).digest('hex');await b.query("INSERT INTO pb_orders(id,actor_id,source_id,target_id,fingerprint,amount_minor,memo,mode,state,created_at) VALUES(?,?,?,?,?,?,?,'system','queued',?)",[requestId,actor.id,source.id,tax.id,fingerprint,String(amount),policy.title,now]);await new PostbankPayments(bank,null,{clock}).post(b,{id:requestId,actor_id:actor.id,amount_minor:String(amount)},source,tax,false);await saveXPAccount(pol,actor.id,creditXP(state,policy.xp,{capXP:Number(season.level_cap)===0?Number.MAX_SAFE_INTEGER:xpAtLevel(Number(season.level_cap),Number(season.curve_base))}),season,keyId,'naib-council-decision',{decisionId:policy.id,dossierId,clanId:seat.clan_id,xp:policy.xp},now);receipt={keyId,feeMinor:String(amount),xp:policy.xp};}});return receipt;
 }
 return{ready:banking.ready,context,charge};
}
