import {reserveExchangeIncentivePool} from './exchange-incentive.mjs';
import {reserveGuildSubsidyPool} from './guild-subsidy.mjs';
import {passageOrganisations,prepareOrganisationPassage} from './imperial-organisation-passage.mjs';
import {createHash,randomUUID} from 'node:crypto';
import {identity} from './auth.mjs';
import {accessFor} from './permissions.mjs';
import {currentOfficeController} from './entity-relations.mjs';
import {STAFF_OFFICE_ACCOUNT_ID} from './organisation-keys.mjs';
import {boardReadStore} from './board-deed-source.mjs';
import {entityId,createPostbankAuthority} from './postbank-authority.mjs';
import {canDebitAccount} from './postbank-authorisations.mjs';
import {ordinaryPaymentAccount} from './postbank-recipient-policy.mjs';
import {PostbankPayments} from './postbank-payments.mjs';
import {atomicBankAccess} from './atomic-bank-access.mjs';
import {polProgressionStore} from './progression-pol.mjs';
import {lockXPAccount,readActiveXPSeason,saveXPAccount} from './progression-xp-store.mjs';
import {creditXP} from './progression-xp-ledger.mjs';
import {levelForXP,xpAtLevel} from './progression-definitions.mjs';
import {PUBLIC_OFFICES} from './public-government.mjs';
import {politicalDecision} from '../control-panel/public/political-decision-policy.mjs';
import {TRADE_WORLDS} from '../control-panel/public/world-trade-policy.mjs';
import {validUuid} from './game-link.mjs';
import {createRealmEventRecord} from './realm-event-records.mjs';
export const POLITICAL_DECISION_SCHEMA=`CREATE TABLE IF NOT EXISTS jarvis_political_decisions(request_id CHAR(36) PRIMARY KEY,key_id CHAR(36) NOT NULL UNIQUE,decision_id VARCHAR(16) NOT NULL,office_key VARCHAR(32) NOT NULL,term_id CHAR(36) NOT NULL,actor_id CHAR(36) NOT NULL,recipient_id CHAR(36),input_hash CHAR(64) NOT NULL,payload_json TEXT NOT NULL,receipt_json TEXT NOT NULL,created_at BIGINT NOT NULL,expires_at BIGINT,KEY decision_cooldown(decision_id,created_at),KEY recipient_honours(recipient_id,expires_at)) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4`;
const fail=(message,status=409)=>{throw Object.assign(Error(message),{status});};
const accountsSQL='SELECT a.*,c.entity_id,e.active entity_active,p.state package_state FROM pb_accounts a JOIN pb_clients c ON c.client_number=a.client_number JOIN pb_entities e ON e.id=c.entity_id JOIN pb_packages p ON p.id=a.package_id';
const fingerprint=x=>createHash('sha256').update(JSON.stringify(x)).digest('hex');
const funding=d=>entityId('office',d.office==='emperor'?'emperor':'leader:'+d.office);
export function politicalDecisionReader(tx,base){const reader=boardReadStore(tx,base);if(tx!==base)reader.readSnapshot=async work=>work(reader);return reader;}
export function decisionInput(input){
 const d=politicalDecision(input?.decisionId),fields=d?.kind==='organisation-passage'?'confirmed,decisionId,requestId,sourceAccount,targetId,targetKind':d?.kind==='ballot'?'confirmed,decisionId,requestId,sourceAccount,terms,title':d?.kind==='agreement'?(d.targetKind==='company'?'confirmed,decisionId,requestId,sourceAccount,targetCompanyId,terms,title':d.targetKind==='person'?'confirmed,decisionId,requestId,sourceAccount,targetPersonId,terms,title':'confirmed,decisionId,requestId,sourceAccount,targetOffice,terms,title'):d?.kind==='proclamation'?'body,confirmed,decisionId,requestId,sourceAccount,title':d?.kind==='event'?'confirmed,decisionId,description,endsAt,requestId,sourceAccount,startsAt,title':d?.kind==='tariff'?'confirmed,decisionId,percent,requestId,sourceAccount':d?.kind==='guild-discount'?'confirmed,decisionId,house,requestId,sourceAccount':['guild-subsidy','exchange-incentive'].includes(d?.kind)?'amountMinor,confirmed,decisionId,requestId,sourceAccount':d?.kind==='clan-grant'?'amountMinor,clanId,confirmed,decisionId,reason,requestId,sourceAccount':d?.kind==='report'?(d.reportType==='political'?(d.reviewKind==='candidate'?'candidateId,confirmed,decisionId,requestId,sourceAccount':'confirmed,decisionId,requestId,sourceAccount,targetOffice'):'confirmed,decisionId,requestId,sourceAccount'):'citation,confirmed,decisionId,recipientId,requestId,sourceAccount';
 if(!d||!input||Object.keys(input).sort().join(',')!==fields||!validUuid(input.requestId)||input.confirmed!==true||typeof input.sourceAccount!=='string'||!/^\d{1,12}$/.test(input.sourceAccount))fail('Review and confirm a registered decision and its funding account.',400);
 const clean=(value,min,max)=>{if(typeof value!=='string'||value.trim().length<min||value.trim().length>max||/[\x00-\x08\x0b\x0c\x0e-\x1f\x7f]/.test(value))fail('Invalid announcement or citation.',400);return value.replaceAll('\r\n','\n').trim();};
 const payload=d.kind==='organisation-passage'?{targetKind:input.targetKind,targetId:input.targetId}:d.kind==='ballot'?{title:clean(input.title,3,100),terms:clean(input.terms,20,4000)}:d.kind==='agreement'?{...(d.targetKind==='company'?{targetCompanyId:input.targetCompanyId}:d.targetKind==='person'?{targetPersonId:input.targetPersonId}:{targetOffice:input.targetOffice}),title:clean(input.title,3,100),terms:clean(input.terms,20,4000)}:d.kind==='proclamation'?{title:clean(input.title,3,120),body:clean(input.body,10,6000)}:d.kind==='event'?{title:clean(input.title,3,100),description:clean(input.description,10,2000),startsAt:input.startsAt,endsAt:input.endsAt}:['guild-subsidy','exchange-incentive'].includes(d.kind)?{amountMinor:input.amountMinor}:d.kind==='clan-grant'?{clanId:typeof input.clanId==='string'?input.clanId.toLowerCase():input.clanId,amountMinor:input.amountMinor,reason:clean(input.reason,10,2000)}:d.kind==='guild-discount'?{house:input.house,percent:d.discountPercent}:d.kind==='tariff'?{percent:input.percent}:d.kind==='report'?(d.reportType==='political'?(d.reviewKind==='candidate'?{candidateId:input.candidateId}:{targetOffice:input.targetOffice}):{}):{recipientId:input.recipientId,citation:clean(input.citation,3,2000)};
 if(d.kind==='organisation-passage'&&(!['clan','company'].includes(payload.targetKind)||!validUuid(payload.targetId)))fail('Choose a current clan or company.',400);
 if(d.kind==='agreement'&&(d.targetKind==='company'?!validUuid(payload.targetCompanyId):d.targetKind==='person'?!validUuid(payload.targetPersonId):!PUBLIC_OFFICES.some(o=>o.key===payload.targetOffice)||payload.targetOffice===d.office))fail('Choose another registered political office.',400);
 if(['guild-subsidy','exchange-incentive'].includes(d.kind)&&(!Number.isSafeInteger(payload.amountMinor)||payload.amountMinor<d.poolMinMinor||payload.amountMinor>d.poolMaxMinor))fail('Choose a funding pool within the published limit.',400);
 if(d.kind==='clan-grant'&&(!validUuid(payload.clanId)||!Number.isSafeInteger(payload.amountMinor)||payload.amountMinor<d.grantMinMinor||payload.amountMinor>d.grantMaxMinor))fail('Choose an eligible clan and a grant within the published budget.',400);
 if(d.kind==='guild-discount'&&!TRADE_WORLDS.some(w=>w.house===payload.house))fail('Choose a native House for the preferred fare.',400);
 if(d.kind==='tariff'&&(!Number.isInteger(payload.percent)||payload.percent<0||payload.percent>5))fail('Choose a Guild surcharge from 0 to 5 percent.',400);
 if(d.kind==='event'&&(!Number.isSafeInteger(payload.startsAt)||!Number.isSafeInteger(payload.endsAt)||payload.startsAt<0||payload.endsAt<=payload.startsAt||payload.endsAt-payload.startsAt>(d.maxEventMs||86400000)))fail('Choose a future session lasting at most '+(d.maxEventMs||86400000)/3600000+' hours.',400);
 if(d.reportType==='political'&&(d.reviewKind==='candidate'?!validUuid(payload.candidateId):!PUBLIC_OFFICES.some(o=>o.key===payload.targetOffice)))fail('Choose a current public candidate or political office.',400);
 if(d.kind==='honour'&&!validUuid(payload.recipientId))fail('Choose an eligible recipient.',400);
 return{d,requestId:input.requestId.toLowerCase(),sourceAccount:input.sourceAccount,payload};
}
export async function officeAuthority(tx,d,actor,now,lock=false){
 const charter=await tx.first("SELECT c.staff_key_id FROM political_office_charters c JOIN organisation_keys k ON k.id=c.staff_key_id AND k.key_type='staff-office-royal' AND k.scope_id=CONCAT('office:',c.office_key) AND k.account_id=? AND k.used_at IS NOT NULL AND k.revoked_at IS NULL WHERE c.office_key=? AND c.charter_kind='royal'"+(lock?' FOR UPDATE':''),[STAFF_OFFICE_ACCOUNT_ID,d.office]);
 if(!charter)return null;
 let holder=await currentOfficeController(tx,d.office,now);if(holder?.userId!==actor?.id)return null;
 if(lock){await tx.first('SELECT id FROM political_office_terms WHERE id=? FOR UPDATE',[holder.termId]);const again=await currentOfficeController(tx,d.office,now);if(again?.userId!==actor.id||again.termId!==holder.termId)return null;holder=again;}
 return holder;
}
export function createPoliticalDecisions(db,bank,keys,deps={}){
 // Unrelated panel routes also run with a read-only/minimal store. They must
 // remain usable; only this decision service requires transactional banking.
 if(typeof db?.query!=='function'||typeof db?.transaction!=='function')return{read:async()=>fail('Decision banking unavailable.',503),execute:async()=>fail('Decision banking unavailable.',503)};
 // The production central pool exposes prepared reads rather than first().
 // Keep every transaction callback on its original connection.
 db={...boardReadStore(db,db),transaction:db.transaction.bind(db)};
 const clock=deps.clock||Date.now,banking=atomicBankAccess(db,bank,{verifyStorage:deps.verifyStorage,bankTables:['pb_guild_subsidies','pb_exchange_incentive_pools'],centralTables:['jarvis_political_decisions','jarvis_political_review_publications','jarvis_political_agreement_replies','jarvis_political_person_replies','jarvis_political_consultations','jarvis_political_consultation_votes','jarvis_council_dossiers','jarvis_council_events','political_proclamations','political_office_terms','political_office_charters','organisation_keys','organisation_key_events','codex_instance_editions','account_audit','jarvis_pol_progression_seasons','jarvis_pol_progression_accounts','jarvis_pol_progression_history','jarvis_pol_progression_outbox','jarvis_clan_faith','jarvis_faith_consents','corrino_companies','site_company_deeds','site_company_members','site_clans','site_clan_deeds','site_clan_charters','site_clan_members','site_game_links','site_accounts']});
 async function accounts(tx,actor,d){const b=banking.view(tx),r=politicalDecisionReader(tx,db),authority=deps.authority||createPostbankAuthority(r,{bank:b,clock});const rights=await authority(actor,{bank:b});return(await b.query(accountsSQL+' WHERE c.entity_id=? AND a.system_key IS NULL ORDER BY a.id',[funding(d)])).filter(a=>ordinaryPaymentAccount(a)&&canDebitAccount(rights,a.entity_id,a.id));}
 const eventBanking=atomicBankAccess(db,bank,{verifyStorage:deps.verifyStorage,bankTables:['jarvis_events','jarvis_event_history']});
 async function recipients(tx,actor,d,search=''){
  if(d.kind!=='honour')return[];
  return tx.query("SELECT a.id,a.username FROM site_accounts a WHERE a.id<>? AND a.password_hash NOT LIKE '!%' AND NOT EXISTS(SELECT 1 FROM site_memorials m WHERE m.user_id=a.id) AND LOWER(a.username) LIKE ?"+(d.house?' AND EXISTS(SELECT 1 FROM site_game_links l JOIN site_character_choices c ON c.minecraft_uuid=l.minecraft_uuid WHERE l.user_id=a.id AND c.faction=?)':'')+' ORDER BY a.username LIMIT 50',[actor.id,'%'+search.toLowerCase().replace(/[\\%_]/g,'')+'%',...(d.house?[d.house]:[])]);
 }
 async function read(actor,id,search=''){
  const d=politicalDecision(id);if(!d)fail('Unknown decision.',400);await banking.ready();if(d.kind==='event')await eventBanking.ready();
  const now=clock(),holder=await officeAuthority(db,d,actor,now),prior=await db.first('SELECT created_at,receipt_json,actor_id,term_id,request_id,key_id,expires_at FROM jarvis_political_decisions WHERE decision_id=? ORDER BY created_at DESC,request_id DESC LIMIT 1',[d.id]),cooldownUntil=prior?Number(prior.created_at)+d.cooldownMs:null;
  const xp=await polProgressionStore(db).first('SELECT effective_xp FROM jarvis_progression_accounts WHERE account_id=?',[actor.id]),seasons=await polProgressionStore(db).query("SELECT * FROM jarvis_progression_seasons WHERE state='active' AND starts_at<=? AND ends_at>?",[now,now]);
  const season=seasons.length===1?seasons[0]:null,level=season?levelForXP(Number(xp?.effective_xp||0),{base:Number(season.curve_base),cap:Number(season.level_cap)||null}):0;
  const choices=holder?await accounts(db,actor,d):[];let reportAvailable=true;if(d.kind==='report'){try{const reporting=d.reportType==='political'?deps.politicalReports:deps.marketReports;if(!reporting)throw Error('No reporting source');await reporting.ready();}catch{reportAvailable=false;}}
  const clans=holder&&d.kind==='clan-grant'&&deps.clanGrants?await deps.clanGrants.targets(db,d):[],grantAvailable=d.kind!=='clan-grant'||!!deps.clanGrants&&clans.length>0,minimum=['guild-subsidy','exchange-incentive'].includes(d.kind)?d.poolMinMinor:d.kind==='clan-grant'?d.grantMinMinor+d.feeMinor:d.feeMinor;
  const diplomacyTargets=holder&&d.kind==='agreement'&&deps.agreements?await deps.agreements.targets(db,d,actor,now):[];
  const organisations=holder&&d.kind==='organisation-passage'?await passageOrganisations(db):[];
  const reviewTargets=holder&&d.reportType==='political'&&reportAvailable?await deps.politicalReports.targets(db,d,now):[],savedReport=holder&&d.kind==='report'&&prior?(d.reportType==='political'?await deps.politicalReports?.current(db,actor,d,prior,now):JSON.parse(prior.receipt_json).report||null):null;
  const pool=holder&&['guild-subsidy','exchange-incentive'].includes(d.kind)&&prior?await banking.view(db).first('SELECT * FROM '+(d.kind==='guild-subsidy'?'pb_guild_subsidies':'pb_exchange_incentive_pools')+' WHERE id=?',[prior.request_id]):null;const subsidyPool=pool?{amountMinor:String(pool.total_minor),spentMinor:String(pool.spent_minor),pendingMinor:String(pool.pending_minor||0),releasedMinor:String(pool.released_minor),endsAt:Number(pool.expires_at),state:pool.state}:null;
  return{...d,subsidyPool,reviewTargets,organisations,diplomacyTargets,clans,grantAvailable,canManage:!!holder,canExecute:(d.reportType!=='political'||reviewTargets.length>0)&&(d.kind!=='organisation-passage'||organisations.length>0)&&(d.kind!=='ballot'||!!deps.consultations)&&(d.kind!=='agreement'||diplomacyTargets.length>0)&&grantAvailable&&reportAvailable&&!!holder&&!!keys&&!!season&&level>=d.level&&(!cooldownUntil||now>=cooldownUntil)&&choices.some(a=>BigInt(a.balance_minor)-BigInt(a.reserved_minor)>=BigInt(minimum)),reportAvailable,report:savedReport,levelNow:level,cooldownUntil,accounts:choices.map(a=>({id:String(a.id),name:a.display_name,number:a.account_number,availableMinor:String(BigInt(a.balance_minor)-BigInt(a.reserved_minor))})),recipients:holder?await recipients(db,actor,d,search):[]};
 }
 async function execute(actor,input){
  const {d,requestId,sourceAccount,payload}=decisionInput(input);if(!keys)fail('Key service unavailable.',503);await banking.ready();if(d.kind==='event')await eventBanking.ready();const digest=fingerprint([actor.id,d.id,sourceAccount,payload]);
  return db.transaction(async tx=>{
   const now=clock(),holder=await officeAuthority(tx,d,actor,now,true);if(!holder)fail('The current elected office holder is required.',403);
   const prior=await tx.first('SELECT * FROM jarvis_political_decisions WHERE request_id=? FOR UPDATE',[requestId]);if(prior){if(prior.actor_id!==actor.id||prior.input_hash!==digest)fail('Decision reference already used.');return{...JSON.parse(prior.receipt_json),replayed:true};}
   const latest=await tx.first('SELECT created_at FROM jarvis_political_decisions WHERE decision_id=? ORDER BY created_at DESC,request_id DESC LIMIT 1',[d.id]);if(latest&&now<Number(latest.created_at)+d.cooldownMs)fail('This office decision is still on cooldown.');
   if(d.kind==='event'){const term=await tx.first('SELECT expires_at FROM political_office_terms WHERE id=?',[holder.termId]);if(payload.startsAt<now+60000||payload.startsAt>now+30*86400000||!term||payload.endsAt>Number(term.expires_at))fail('Schedule the session at least one minute ahead, within 30 days and before this mandate ends.');}
   if(d.kind==='honour'){
    // Lock both the account and its current House link before revalidating the target.
    await tx.first('SELECT id FROM site_accounts WHERE id=? FOR UPDATE',[payload.recipientId]);
    if(d.house){const l=await tx.first('SELECT minecraft_uuid FROM site_game_links WHERE user_id=? FOR UPDATE',[payload.recipientId]);if(l)await tx.first('SELECT minecraft_uuid FROM site_character_choices WHERE minecraft_uuid=? FOR UPDATE',[l.minecraft_uuid]);}
    const recipient=await tx.first("SELECT a.id FROM site_accounts a WHERE a.id=? AND a.id<>? AND a.password_hash NOT LIKE '!%' AND NOT EXISTS(SELECT 1 FROM site_memorials m WHERE m.user_id=a.id)"+(d.house?' AND EXISTS(SELECT 1 FROM site_game_links l JOIN site_character_choices c ON c.minecraft_uuid=l.minecraft_uuid WHERE l.user_id=a.id AND c.faction=?)':''),[payload.recipientId,actor.id,...(d.house?[d.house]:[])]);
    if(!recipient)fail('Choose another active player'+(d.house?' from this House':'')+'.',403);
   }
   const b=banking.view(tx);await b.first('SELECT id FROM pb_entities WHERE id=? FOR SHARE',[funding(d)]);
   let grant=null;if(d.kind==='clan-grant'){if(!deps.clanGrants)fail('Clan grant records unavailable.',503);grant=await deps.clanGrants.resolve(tx,b,d,payload.clanId);}
   const subsidy=['guild-subsidy','exchange-incentive'].includes(d.kind);const taxMeta=grant?.account||await b.first(d.kind==='guild-subsidy'?"SELECT id FROM pb_accounts WHERE system_key='sys_game_treasury'":"SELECT id FROM pb_accounts WHERE system_key='sys_tax_treasury'");if(!taxMeta)fail('Receiving treasury unavailable.',503);
   const adminMeta=grant&&d.feeMinor?await b.first("SELECT id FROM pb_accounts WHERE system_key='sys_tax_treasury'"):null;if(grant&&d.feeMinor&&!adminMeta)fail('Administrative treasury unavailable.',503);
   const lockedIds=[sourceAccount,taxMeta.id,...(adminMeta?[adminMeta.id]:[])];await b.query('SELECT id FROM pb_accounts WHERE id IN ('+lockedIds.map(()=>'?').join(',')+') ORDER BY id FOR UPDATE',lockedIds);
   const source=(await accounts(tx,actor,d)).find(a=>String(a.id)===sourceAccount),tax=await b.first(grant?accountsSQL+' WHERE a.id=?':'SELECT * FROM pb_accounts WHERE id=?',[taxMeta.id]),amount=BigInt(grant||subsidy?payload.amountMinor:d.feeMinor),adminAmount=BigInt(grant?d.feeMinor:0),admin=adminMeta?await b.first('SELECT * FROM pb_accounts WHERE id=?',[adminMeta.id]):null;
   if(!source)fail('Choose an authorised office funding account.',403);
   if(!tax||tax.state!=='active'||grant&&!ordinaryPaymentAccount(tax)||String(source.id)===String(tax.id)||BigInt(source.balance_minor)-BigInt(source.reserved_minor)<amount+adminAmount||BigInt(tax.balance_minor)+amount>9223372036854775807n)fail('Insufficient funds or unavailable treasury.');
   if(adminAmount&&(!admin||admin.system_key!=='sys_tax_treasury'||admin.state!=='active'||[source.id,tax.id].map(String).includes(String(admin.id))||BigInt(admin.balance_minor)+adminAmount>9223372036854775807n))fail('Administrative treasury unavailable.');
   const pol=polProgressionStore(tx),season=await readActiveXPSeason(pol,now),state=await lockXPAccount(pol,actor.id,now),level=levelForXP(state.effectiveXP,{base:Number(season.curve_base),cap:Number(season.level_cap)||null});if(level<d.level)fail('Reputation level '+d.level+' is required.',403);
   let report=null;if(d.kind==='report'){const reporting=d.reportType==='political'?deps.politicalReports:deps.marketReports;if(!reporting)fail('Verified reporting unavailable. No decision was charged.',503);report=d.reportType==='political'?await reporting.report(tx,d,payload,now,holder):await reporting.report(tx,d,now);}
   const organisationPassage=d.kind==='organisation-passage'?await prepareOrganisationPassage(tx,payload,holder,now):null;
   let agreement=null;if(d.kind==='agreement'){if(!deps.agreements)fail('Political agreements unavailable.',503);agreement=await deps.agreements.create(tx,{d,actor,payload,holder,now});}
   let ballot=null;if(d.kind==='ballot'){if(!deps.consultations)fail('Consultations unavailable.',503);ballot=await deps.consultations.create(tx,{d,holder,now,requestId,payload});}
   const rewardXP=subsidy?Math.max(1,Math.floor(d.xp*payload.amountMinor/d.poolMaxMinor)):grant?Math.max(1,Math.floor(d.xp*payload.amountMinor/d.grantMaxMinor)):d.xp;
   const subsidyExpiry=subsidy?Math.min(now+d.durationMs,Number((await tx.first('SELECT expires_at FROM political_office_terms WHERE id=?',[holder.termId]))?.expires_at||0)):null;if(subsidy&&subsidyExpiry<=now)fail('The office mandate has expired.');
   let receipt;
   await keys.issue({accountId:STAFF_OFFICE_ACCOUNT_ID,keyType:'entity-state',scopeId:'state:political-decision:'+requestId,transactionStore:tx,authorize:async(_,{keyId})=>{
    const effectId=randomUUID(),expiresAt=subsidyExpiry??report?.expiresAt??organisationPassage?.expiresAt??(d.durationMs?now+d.durationMs:null);
    receipt={ok:true,requestId,keyId,effectId,decisionId:d.id,feeMinor:subsidy?'0':String(amount+adminAmount),adminFeeMinor:String(adminAmount),xp:rewardXP,expiresAt,cooldownUntil:now+d.cooldownMs,...(organisationPassage?{organisationPassage}:{}),...(report?{report}:{}),...(agreement?{agreement}:{}),...(ballot?{ballot}:{}),...(grant?{grant:{clanId:grant.clanId,clanName:grant.clanName,amountMinor:String(amount),basicFallback:grant.basic,recipientKind:grant.recipientKind}}:{})};
    if(subsidy){const args={requestId,keyId,actorId:actor.id,sourceId:source.id,amountMinor:payload.amountMinor,expiresAt};if(d.kind==='guild-subsidy')receipt.subsidy=await reserveGuildSubsidyPool(b,args);else receipt.incentive=await reserveExchangeIncentivePool(b,args);}else{await b.query("INSERT INTO pb_orders(id,actor_id,source_id,target_id,fingerprint,amount_minor,memo,mode,state,created_at) VALUES(?,?,?,?,?,?,?,'system','queued',?)",[requestId,actor.id,source.id,tax.id,digest,String(amount),d.title,now]);await new PostbankPayments(bank,null,{clock}).post(b,{id:requestId,actor_id:actor.id,amount_minor:String(amount)},source,tax,false);}
    if(adminAmount){const adminId=randomUUID(),remaining=await b.first(accountsSQL+' WHERE a.id=?',[source.id]);await b.query("INSERT INTO pb_orders(id,actor_id,source_id,target_id,fingerprint,amount_minor,memo,mode,state,created_at) VALUES(?,?,?,?,?,?,?,'system','queued',?)",[adminId,actor.id,source.id,admin.id,fingerprint([requestId,d.id,'administration']),String(adminAmount),d.title+' administration',now]);await new PostbankPayments(bank,null,{clock}).post(b,{id:adminId,actor_id:actor.id,amount_minor:String(adminAmount)},remaining,admin,false);}
    if(d.kind==='proclamation')await tx.query('INSERT INTO political_proclamations(id,request_id,scope,title,body,author_id,created_at,version) VALUES(?,?,?,?,?,?,?,1)',[effectId,requestId,d.scope||'imperium',payload.title,payload.body,actor.id,now]);
    if(d.kind==='event'){const event=await createRealmEventRecord(eventBanking.view(tx),actor,{requestId,kind:'politics',scopeId:d.office,...payload},now);receipt.eventId=event.eventId;receipt.calendarScope=d.office;}
    const updated=creditXP(state,rewardXP,{capXP:Number(season.level_cap)===0?Number.MAX_SAFE_INTEGER:xpAtLevel(Number(season.level_cap),Number(season.curve_base))});
    await saveXPAccount(pol,actor.id,updated,season,keyId,'political-decision',{decisionId:d.id,termId:holder.termId,xp:rewardXP},now);
    await tx.query('INSERT INTO jarvis_political_decisions(request_id,key_id,decision_id,office_key,term_id,actor_id,recipient_id,input_hash,payload_json,receipt_json,created_at,expires_at) VALUES(?,?,?,?,?,?,?,?,?,?,?,?)',[requestId,keyId,d.id,d.office,holder.termId,actor.id,agreement?.targetActorId||payload.recipientId||null,digest,JSON.stringify(payload),JSON.stringify(receipt),now,expiresAt]);
   }});return receipt;
  });
 }
 return{read,execute};
}
export async function politicalHonours(db,userId,now=Date.now()){
 if(!db.politicalDecisionsEnabled)return[];
 const rows=await db.query("SELECT d.* FROM jarvis_political_decisions d JOIN organisation_keys k ON k.id=d.key_id AND k.account_id=? AND k.key_type='entity-state' AND k.scope_id=CONCAT('state:political-decision:',d.request_id) AND k.revoked_at IS NULL WHERE d.recipient_id=? AND d.created_at<=? AND d.expires_at>? ORDER BY d.created_at DESC,d.request_id DESC",[STAFF_OFFICE_ACCOUNT_ID,userId,now,now]);
 const seen=new Set();return rows.filter(r=>{if(seen.has(r.decision_id))return false;seen.add(r.decision_id);return politicalDecision(r.decision_id)?.kind==='honour';}).map(r=>{const d=politicalDecision(r.decision_id),office=PUBLIC_OFFICES.find(o=>o.key===d.office);return{temporary:true,category:'CEREMONIAL HONOUR',title:d.title,seal:'https://www.dunerealms.com/assets/seals/'+office.art,citation:JSON.parse(r.payload_json).citation+'\nValid until '+new Date(Number(r.expires_at)).toISOString().slice(0,10),expiresAt:Number(r.expires_at)};});
}
export function createPoliticalDecisionAPI(db,service,{origin='https://cp.dunerealms.com',authenticate=r=>identity(r,db),access=a=>accessFor(db,a)}={}){
 const reply=(v,status=200)=>Response.json(v,{status,headers:{'Cache-Control':'private, no-store',Vary:'Cookie'}});
 return async request=>{try{
  const user=await authenticate(request);if(!user)return reply({message:'Sign in first.'},401);if(!(await access(user)).nodes.includes('web.menu.game'))return reply({message:'Player access required.'},403);
  const url=new URL(request.url);if(request.method==='GET'){if([...url.searchParams.keys()].some(k=>!['decisionId','search'].includes(k))||url.searchParams.getAll('decisionId').length!==1||url.searchParams.getAll('search').length>1||(url.searchParams.get('search')||'').length>64)return reply({message:'Invalid decision request.'},400);return reply(await service.read(user,url.searchParams.get('decisionId'),url.searchParams.get('search')||''));}
  if(request.method!=='POST')return reply({message:'Method not allowed.'},405);if(url.search)return reply({message:'Query overrides rejected.'},400);if(request.headers.get('origin')!==origin)return reply({message:'Origin rejected.'},403);if(!/^application\/json(?:;|$)/i.test(request.headers.get('content-type')||''))return reply({message:'JSON required.'},415);
  const raw=await request.text();if(raw.length>10000)return reply({message:'Request too large.'},413);let input;try{input=JSON.parse(raw);}catch{return reply({message:'Invalid decision.'},400);}return reply(await service.execute(user,input));
 }catch(e){return reply({message:e.status?e.message:'Decision was not confirmed. Refresh before retrying.'},e.status||503);}};
}
