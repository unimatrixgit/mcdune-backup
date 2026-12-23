import {snapshotPersonalNetworth} from './personal-networth.mjs';
import {canInspectAllBankAccounts,ordinaryPaymentAccount,bankRecipientAllowed} from './postbank-recipient-policy.mjs';
import {CentralScheduler} from './central-scheduler.mjs';
import {PostbankPayroll} from './postbank-payroll.mjs';
import {PostbankRatePublications} from './postbank-rate-publications.mjs';
import {PostbankStandingInstructions} from './postbank-standing-instructions.mjs';
import {PostbankTransferSecurity} from './postbank-transfer-security.mjs';
import {PostbankCreditEngine} from './postbank-credit-engine.mjs';
import {canViewAccount,canDebitAccount} from './postbank-authorisations.mjs';
import {reconcilePostbankClans} from './postbank-registry.mjs';
import {PostbankStatementArchive,statementSettings} from './postbank-statement-archive.mjs';
import {createHash,randomUUID} from 'node:crypto';
import {BankError} from './postbank-service.mjs';
import {PACKAGES,transferAmount,money,validBankNumber} from './postbank-catalogue.mjs';
import {createPostbankAuthority} from './postbank-authority.mjs';
const uuid=s=>typeof s==='string'&&/^[a-f0-9]{8}(?:-[a-f0-9]{4}){3}-[a-f0-9]{12}$/i.test(s);
const accountSQL='SELECT a.*,c.entity_id,e.kind,e.external_key,e.active AS entity_active,e.display_name AS holder,p.package_key,p.state AS package_state FROM pb_accounts a LEFT JOIN pb_clients c ON c.client_number=a.client_number LEFT JOIN pb_entities e ON e.id=c.entity_id LEFT JOIN pb_packages p ON p.id=a.package_id';
const payable=ordinaryPaymentAccount;
const receipt=o=>({paymentId:o.id,state:o.state,amount:money(o.amount_minor),reference:o.memo,mode:o.mode,createdAt:Number(o.created_at),postedAt:o.posted_at?Number(o.posted_at):null,failure:o.failure||null});
export const ownPayment=(source,target,user)=>source.kind==='person'&&source.external_key===user.id&&source.client_number===target.client_number;
export class PostbankPayments{
 constructor(db,authority,{clock=Date.now,makeId=randomUUID,resolveUser=async()=>null,security=null,canInspectAll=async()=>false}={}){this.db=db;this.authority=authority;this.clock=clock;this.makeId=makeId;this.resolveUser=resolveUser;this.security=security;this.canInspectAll=canInspectAll;}
 async accounts(user){
  const context=await this.authority(user),all=await this.canInspectAll(user),entities=context.entities.filter(e=>e.canView);if(!all&&!entities.length)return [];
  const rows=all?await this.db.query(accountSQL+" WHERE a.system_key IS NULL OR a.system_key<>'sys_payroll_po' ORDER BY a.id"):await this.db.query(accountSQL+' WHERE c.entity_id IN ('+entities.map(()=>'?').join(',')+') ORDER BY a.id',entities.map(e=>e.id));
  return rows.filter(a=>all||canViewAccount(context,a.entity_id,a.id)).map(a=>({id:String(a.id),number:a.account_number,name:a.display_name,holder:a.holder||a.display_name,entityId:a.entity_id,kind:a.kind,isPersonalOwner:a.kind==='person'&&a.external_key===user.id,state:a.state,type:a.type_code,canView:canViewAccount(context,a.entity_id,a.id),canReceive:bankRecipientAllowed(a,all),available:money(BigInt(a.balance_minor)-BigInt(a.reserved_minor)),canDebit:payable(a)&&canDebitAccount(context,a.entity_id,a.id),unlimitedInstant:PACKAGES.find(p=>p.key===a.package_key)?.unlimitedInstant===true,instantQuota:PACKAGES.find(p=>p.key===a.package_key)?.instant||0}));
 }
 async recipients(user,query){return (await this.recipientPage(user,query)).recipients;}
 async recipientPage(user,query,{page=1}={}){
  if(typeof query!=='string'||query.trim().length<3||query.trim().length>80||!Number.isInteger(page)||page<1||page>10000)throw new BankError('Enter at least three characters of a name or account number, and a valid page.');
  const all=await this.canInspectAll(user),escape=value=>'%'+value.replace(/[!%_]/g,c=>'!'+c)+'%',term=escape(query.trim()),numberTerm=escape(query.replace(/\s/g,'').toUpperCase());
  // Filter before pagination so ineligible matches cannot hide payable accounts.
  const eligibility=all?"(a.system_key IS NULL OR a.system_key<>'sys_payroll_po') AND (a.system_key IS NOT NULL OR e.active=1 AND p.state='active')":"a.system_key IS NULL AND a.type_code<>'106' AND e.active=1 AND p.state='active'";
  const rows=await this.db.query(accountSQL+" WHERE a.state='active' AND "+eligibility+" AND (e.display_name LIKE ? ESCAPE '!' OR a.display_name LIKE ? ESCAPE '!' OR a.account_number LIKE ? ESCAPE '!' OR EXISTS (SELECT 1 FROM pb_beneficiaries b WHERE b.account_id=a.id AND b.owner_id=? AND b.label LIKE ? ESCAPE '!')) ORDER BY COALESCE(e.display_name,a.display_name),a.id LIMIT 26 OFFSET "+((page-1)*25),[term,term,numberTerm,user.id,term]);
  if(all&&!await this.canInspectAll(user))throw new BankError('Your beneficiary search authority changed. Search again.',403);
  return {recipients:rows.slice(0,25).filter(a=>bankRecipientAllowed(a,all)).map(a=>({number:a.account_number,name:a.display_name,holder:a.holder||a.display_name})),page,hasMore:rows.length>25};
 }
 async transfer(user,input,{revalidate=async()=>user}={}){
  const allowed=['requestId','sourceAccount','targetNumber','amount','reference','mode','confirmed','paymentSecret'];
  if(!input||Object.keys(input).some(k=>!allowed.includes(k))||input.paymentSecret!==undefined&&(typeof input.paymentSecret!=='string'||input.paymentSecret.length>256)||!uuid(input.requestId)||typeof input.sourceAccount!=='string'||!/^\d{1,12}$/.test(input.sourceAccount)||!['standard','instant'].includes(input.mode)||typeof input.reference!=='string'||!input.reference.trim()||input.reference.trim().length>140||/[\u0000-\u001f]/.test(input.reference)||typeof input.confirmed!=='boolean')throw new BankError('Complete the transfer amount, reference and beneficiary details.');
  let amount;try{amount=transferAmount(input.amount);}catch(e){throw new BankError(e.message);}
  const targetNumber=typeof input.targetNumber==='string'?input.targetNumber.replace(/\s/g,'').toUpperCase():'';if(!validBankNumber(targetNumber))throw new BankError('Select or verify a valid beneficiary account.');
  const context=await this.authority(user),source=await this.db.first(accountSQL+' WHERE a.id=?',[input.sourceAccount]),target=await this.db.first(accountSQL+' WHERE a.account_number=?',[targetNumber]);
  if(!source||!canDebitAccount(context,source.entity_id,source.id))throw new BankError('You cannot debit this account.',403);
  if(!target)throw new BankError('The beneficiary account is not available.');
  if(String(source.id)===String(target.id))throw new BankError('Choose two different accounts.');
  if(!ownPayment(source,target,user)&&!input.confirmed)throw new BankError('Confirm the beneficiary before sending this transfer.');
  const reference=input.reference.trim(),fingerprint=createHash('sha256').update(JSON.stringify([user.id,input.sourceAccount,targetNumber,amount.toString(),reference,input.mode])).digest('hex');
  const securityProof=await this.security?.preflight(user,{mode:input.mode,amount,paymentSecret:input.paymentSecret});
  return this.db.transaction(async tx=>{
   for(const id of [...new Set([source.entity_id,target.entity_id].filter(Boolean))].sort())await tx.first('SELECT id FROM pb_entities WHERE id=? FOR UPDATE',[id]);
   const previous=await tx.first('SELECT * FROM pb_orders WHERE id=?',[input.requestId]);
   if(previous){if(previous.actor_id!==user.id||previous.fingerprint!==fingerprint)throw new BankError('This payment reference was already used for a different instruction.',409);return {...receipt(previous),replayed:true};}
   const rows=await tx.query(accountSQL+' WHERE a.id IN (?,?) ORDER BY a.id FOR UPDATE',[source.id,target.id]);
   const debit=rows.find(a=>String(a.id)===String(source.id)),credit=rows.find(a=>String(a.id)===String(target.id));
   if(!credit)throw new BankError('The beneficiary account is no longer available.',409);
   if(!payable(debit))throw new BankError('The source must be an active payment account.',409);
   if(BigInt(debit.balance_minor)-BigInt(debit.reserved_minor)<amount)throw new BankError('Insufficient available funds.',409);
   if(BigInt(credit.balance_minor)+amount>9223372036854775807n)throw new BankError('The beneficiary balance limit would be exceeded.',409);
   const fresh=await revalidate();if(!fresh||fresh.id!==user.id)throw new BankError('Your session changed. The transfer was not sent.',409);
   const latest=await this.authority(fresh,{bank:tx});if(!canDebitAccount(latest,debit.entity_id,debit.id))throw new BankError('Your authority to debit this account has expired.',403);
   if(!bankRecipientAllowed(credit,await this.canInspectAll(fresh)))throw new BankError('The beneficiary is unavailable or outside your payment authority.',409);
   const now=this.clock();
   if(input.mode==='instant'){
    if(this.security)await this.security.assertCurrent(tx,fresh,amount,securityProof);
    const plan=PACKAGES.find(p=>p.key===debit.package_key),unlimited=plan?.unlimitedInstant===true,quota=plan?.instant||0;if(!unlimited&&!quota)throw new BankError('This package does not include instant payments. Choose standard processing.');
    const parts=new Intl.DateTimeFormat('en-CA',{timeZone:'Europe/Brussels',year:'numeric',month:'2-digit'}).formatToParts(new Date(now));const month=parts.find(p=>p.type==='year').value+'-'+parts.find(p=>p.type==='month').value;
    await tx.query('INSERT INTO pb_instant_usage(package_id,month,used) VALUES(?,?,0) ON DUPLICATE KEY UPDATE package_id=VALUES(package_id)',[debit.package_id,month]);
    const usage=await tx.first('SELECT used FROM pb_instant_usage WHERE package_id=? AND month=? FOR UPDATE',[debit.package_id,month]);
    if(!unlimited&&Number(usage.used)>=quota)throw new BankError('Your package instant allowance is used up for this month. Choose standard processing.',409);
    await tx.query('UPDATE pb_instant_usage SET used=used+1 WHERE package_id=? AND month=?',[debit.package_id,month]);
   }
   await tx.query('INSERT INTO pb_orders(id,actor_id,source_id,target_id,fingerprint,amount_minor,memo,mode,state,created_at) VALUES(?,?,?,?,?,?,?,?,?,?)',[input.requestId,user.id,debit.id,credit.id,fingerprint,amount.toString(),reference,input.mode,'queued',now]);
   if(input.mode==='standard')await tx.query('UPDATE pb_accounts SET reserved_minor=reserved_minor+? WHERE id=?',[amount.toString(),debit.id]);
   else await this.post(tx,{id:input.requestId,actor_id:user.id,amount_minor:amount.toString()},debit,credit,false);
   await tx.query('INSERT INTO pb_audit(id,actor_id,action,entity_id,details,created_at) VALUES(?,?,?,?,?,?)',[this.makeId(),user.id,'transfer_submitted',debit.entity_id,JSON.stringify({paymentId:input.requestId,mode:input.mode}),now]);
   return {...receipt(await tx.first('SELECT * FROM pb_orders WHERE id=?',[input.requestId])),replayed:false};
  });
 }
 async post(tx,order,source,target,reserved){
  const amount=BigInt(order.amount_minor),debit=BigInt(source.balance_minor)-amount,credit=BigInt(target.balance_minor)+amount,now=this.clock();
  if(debit<0n||credit>9223372036854775807n)throw new BankError('The transfer cannot be posted safely.',409);
  await tx.query('UPDATE pb_accounts SET balance_minor=?,reserved_minor=reserved_minor-? WHERE id=?',[debit.toString(),reserved?amount.toString():'0',source.id]);
  await tx.query('UPDATE pb_accounts SET balance_minor=? WHERE id=?',[credit.toString(),target.id]);
  for(const [account,value,balance]of [[source,-amount,debit],[target,amount,credit]])await tx.query('INSERT INTO pb_entries(order_id,account_id,amount_minor,balance_after_minor,created_at) VALUES(?,?,?,?,?)',[order.id,account.id,value.toString(),balance.toString(),now]);
  await tx.query("UPDATE pb_orders SET state='posted',posted_at=? WHERE id=?",[now,order.id]);
  await tx.query('INSERT INTO pb_audit(id,actor_id,action,entity_id,details,created_at) VALUES(?,?,?,?,?,?)',[this.makeId(),order.actor_id,'transfer_posted',source.entity_id,JSON.stringify({paymentId:order.id}),now]);
 }
 async processQueue({cutoff=Number.MAX_SAFE_INTEGER,skip=[]}={}){
  if(!Number.isSafeInteger(cutoff)||cutoff<0||!Array.isArray(skip)||skip.length>1000||skip.some(id=>!uuid(id)))throw new BankError('Invalid settlement window.');
  const orders=await this.db.query("SELECT id,actor_id FROM pb_orders WHERE state='queued' AND mode='standard' AND created_at<=?"+(skip.length?' AND id NOT IN ('+skip.map(()=>'?').join(',')+')':'')+' ORDER BY created_at,id LIMIT 25',[cutoff,...skip]);let posted=0,rejected=0,failed=0;const failedIds=[];
  for(const item of orders){try{
   // Actor identity and authority are reloaded inside the posting transaction.
   const outcome=await this.db.transaction(async tx=>{
    const meta=await tx.first('SELECT source_id,target_id FROM pb_orders WHERE id=?',[item.id]);if(!meta)return null;
    const refs=await tx.query('SELECT c.entity_id FROM pb_accounts a JOIN pb_clients c ON c.client_number=a.client_number WHERE a.id IN (?,?) ORDER BY c.entity_id',[meta.source_id,meta.target_id]);
    for(const id of [...new Set(refs.map(r=>r.entity_id))].sort())await tx.first('SELECT id FROM pb_entities WHERE id=? FOR UPDATE',[id]);
    const order=await tx.first('SELECT * FROM pb_orders WHERE id=? FOR UPDATE',[item.id]);if(!order||order.state!=='queued')return null;
    const rows=await tx.query(accountSQL+' WHERE a.id IN (?,?) ORDER BY a.id FOR UPDATE',[order.source_id,order.target_id]),source=rows.find(a=>String(a.id)===String(order.source_id)),target=rows.find(a=>String(a.id)===String(order.target_id));
    const amount=BigInt(order.amount_minor);if(!source||BigInt(source.reserved_minor)<amount)throw new BankError('A queued reservation requires reconciliation.',409);
    // Re-read authority while financial rows are locked; offices may have expired since submission.
    const latestActor=await this.resolveUser(item.actor_id);const latest=latestActor?await this.authority(latestActor,{bank:tx}):null;
    const allowed=latest&&canDebitAccount(latest,source.entity_id,source.id);
    if(!allowed||!payable(source)||!bankRecipientAllowed(target,latestActor?await this.canInspectAll(latestActor):false)||BigInt(source.balance_minor)<amount||BigInt(target.balance_minor)+amount>9223372036854775807n){
     await tx.query('UPDATE pb_accounts SET reserved_minor=reserved_minor-? WHERE id=?',[amount.toString(),source.id]);
     await tx.query("UPDATE pb_orders SET state='rejected',failure=? WHERE id=?",[!allowed?'Account authority is no longer valid.':'An account is unavailable or has insufficient funds.',order.id]);
     await tx.query('INSERT INTO pb_audit(id,actor_id,action,entity_id,details,created_at) VALUES(?,?,?,?,?,?)',[this.makeId(),item.actor_id,'transfer_rejected',source.entity_id,JSON.stringify({paymentId:order.id}),this.clock()]);return 'rejected';
    }
    await this.post(tx,order,source,target,true);return 'posted';
   });
   if(outcome==='posted')posted++;if(outcome==='rejected')rejected++;
  }catch{failed++;failedIds.push(item.id);}}
  return {posted,rejected,failed,failedIds,attempted:orders.length};
 }
 async processClaimBatches({cutoff}={}){
  if(!Number.isSafeInteger(cutoff)||cutoff<0)throw new BankError('Invalid settlement window.');
  const batches=await this.db.query("SELECT b.order_id,b.entity_id,b.payer_entity_id FROM pb_claim_batches b JOIN pb_orders o ON o.id=b.order_id WHERE b.due_at<=? AND o.state='queued' ORDER BY b.due_at,b.order_id LIMIT 25",[cutoff]);let posted=0,failed=0;
  for(const batch of batches)try{await this.db.transaction(async tx=>{
   for(const id of [...new Set([batch.entity_id,batch.payer_entity_id||batch.entity_id])].sort())await tx.first('SELECT id FROM pb_entities WHERE id=? FOR UPDATE',[id]);
   const order=await tx.first('SELECT * FROM pb_orders WHERE id=? FOR UPDATE',[batch.order_id]);if(!order||order.state!=='queued')return;
   const rows=await tx.query(accountSQL+' WHERE a.id IN (?,?) ORDER BY a.id FOR UPDATE',[order.source_id,order.target_id]),source=rows.find(a=>String(a.id)===String(order.source_id)),tax=rows.find(a=>String(a.id)===String(order.target_id)),amount=BigInt(order.amount_minor);
   // This is an already accepted product liability, not a revocable transfer.
   // If reconciliation is needed, keep the hold and retry; never free money
   // after its claim capacity has been granted.
   const parts=await tx.first('SELECT SUM(o.amount_minor) total FROM pb_claim_batch_items i JOIN pb_orders o ON o.id=i.request_id WHERE i.order_id=?',[order.id]);
   if(order.mode!=='claims'||source?.entity_id!==(batch.payer_entity_id||batch.entity_id)||tax?.system_key!=='sys_tax_treasury'||source.state!=='active'||tax.state!=='active'||amount<=0n||BigInt(parts.total||0)!==amount||BigInt(source.reserved_minor)<amount||BigInt(source.balance_minor)<amount)throw new BankError('Claim settlement requires reconciliation.',409);
   await this.post(tx,order,source,tax,true);posted++;
  });}catch{failed++;}
  return {posted,failed,attempted:batches.length};
 }
 async activity(user,{accountId=null,page=1,q='',state='',from='',to=''}={}){
  if(!Number.isInteger(page)||page<1||page>10000||accountId!==null&&!/^\d{1,12}$/.test(accountId))throw new BankError('Select a valid account and page.');
  const now=this.clock(),windowStart=now-30*86400000;
  if(typeof q!=='string'||q.length>80||typeof state!=='string'||!['','queued','posted','rejected'].includes(state))throw new BankError('Choose valid transaction filters.');
  const day=value=>{if(typeof value!=='string'||!/^\d{4}-\d{2}-\d{2}$/.test(value)||new Date(value+'T00:00:00Z').toISOString().slice(0,10)!==value)throw new BankError('Choose a valid date.');return Date.parse(value+'T00:00:00Z');};
  const start=from?Math.max(windowStart,day(from)):windowStart,end=to?Math.min(now+1,day(to)+86400000):now+1;
  if(start>=end)throw new BankError('Choose dates within the last 30 days.');
  const context=await this.authority(user),all=await this.canInspectAll(user),ids=context.entities.filter(e=>e.canView).map(e=>e.id);if(!all&&!ids.length)return {records:[],hasMore:false,page};
  const accounts=all?await this.db.query(accountSQL+" WHERE a.system_key IS NULL OR a.system_key<>'sys_payroll_po' ORDER BY a.id"):await this.db.query(accountSQL+' WHERE c.entity_id IN ('+ids.map(()=>'?').join(',')+') ORDER BY a.id',ids);
  const allowedAccounts=accounts.filter(a=>all||canViewAccount(context,a.entity_id,a.id));const visible=accountId?allowedAccounts.filter(a=>String(a.id)===accountId):allowedAccounts;if(accountId&&!visible.length)throw new BankError('You cannot view this account.',403);if(!visible.length)return {records:[],hasMore:false,page};
  const values=visible.map(a=>String(a.id)),marks=values.map(()=>'?').join(',');
  const search=q.trim()?'%'+q.trim().replace(/[!%_]/g,c=>'!'+c)+'%':null;
  const extra=" AND o.mode<>'claimref' AND o.created_at>=? AND o.created_at<?"+(state?' AND o.state=?':'')+(search?" AND (o.memo LIKE ? ESCAPE '!' OR COALESCE(es.display_name,s.display_name) LIKE ? ESCAPE '!' OR COALESCE(et.display_name,t.display_name) LIKE ? ESCAPE '!' OR s.account_number LIKE ? ESCAPE '!' OR t.account_number LIKE ? ESCAPE '!')":'');
  const params=[...values,...values,start,end,...(state?[state]:[]),...(search?Array(5).fill(search):[])];
  const rows=await this.db.query('SELECT o.*,s.account_number source_number,t.account_number target_number,CASE WHEN o.mode=\'grant\' AND s.system_key=\'sys_bank_capital_issuer\' THEN \'Grand Nagus\' ELSE COALESCE(es.display_name,s.display_name) END source_name,COALESCE(et.display_name,t.display_name) target_name FROM pb_orders o JOIN pb_accounts s ON s.id=o.source_id LEFT JOIN pb_clients cs ON cs.client_number=s.client_number LEFT JOIN pb_entities es ON es.id=cs.entity_id JOIN pb_accounts t ON t.id=o.target_id LEFT JOIN pb_clients ct ON ct.client_number=t.client_number LEFT JOIN pb_entities et ON et.id=ct.entity_id WHERE (o.source_id IN ('+marks+') OR o.target_id IN ('+marks+'))'+extra+' ORDER BY o.created_at DESC,o.id DESC LIMIT 26 OFFSET '+((page-1)*25),params);
  const records=[];for(const o of rows.slice(0,25)){
   const entry=accountId?await this.db.first('SELECT amount_minor,balance_after_minor FROM pb_entries WHERE order_id=? AND account_id=?',[o.id,accountId]):null;
   const claimItems=o.mode==='claims'?(await this.db.query('SELECT o.id,o.memo,o.amount_minor FROM pb_claim_batch_items i JOIN pb_orders o ON o.id=i.request_id WHERE i.order_id=? ORDER BY o.created_at,o.id',[o.id])).map(r=>({reference:r.memo,amount:money(r.amount_minor),requestId:r.id})):[];
   records.push({...receipt(o),claimItems,from:{name:o.source_name,number:o.source_number},to:{name:o.target_name,number:o.target_number},direction:entry?BigInt(entry.amount_minor)<0n?'debit':'credit':values.includes(String(o.source_id))?values.includes(String(o.target_id))?'internal':'debit':'credit',balanceAfter:entry?money(entry.balance_after_minor):null});
  }
  return {records,hasMore:rows.length>25,page,window:{from:windowStart,to:now,days:30}};
 }
}
export function createPostbankPayments(central,bank,deps={}){return bank?new PostbankPayments(bank,deps.authority||createPostbankAuthority(central,{bank}),{...deps,canInspectAll:deps.canInspectAll||(user=>canInspectAllBankAccounts(central,user)),security:deps.security||new PostbankTransferSecurity(bank,central,deps),resolveUser:deps.resolveUser||(id=>central.prepare("SELECT id,username,display_name,role FROM site_accounts WHERE id=? AND password_hash NOT LIKE '!%'").bind(id).first())}):null;}
// Fixed four-hour settlement windows in the bank's Brussels calendar, including DST.
const calendar=new Intl.DateTimeFormat('en-GB',{timeZone:'Europe/Brussels',year:'numeric',month:'2-digit',day:'2-digit',hour:'2-digit',minute:'2-digit',second:'2-digit',hourCycle:'h23'});
const partsAt=time=>Object.fromEntries(calendar.formatToParts(new Date(time)).filter(p=>p.type!=='literal').map(p=>[p.type,Number(p.value)]));
function localTimeUTC(year,month,day,hour){
 const wanted=Date.UTC(year,month-1,day,hour);let guess=wanted;
 for(let i=0;i<5;i++){const p=partsAt(guess),actual=Date.UTC(p.year,p.month-1,p.day,p.hour,p.minute,p.second),delta=wanted-actual;if(!delta)return guess;guess+=delta;}
 throw Error('The bank settlement calendar could not be resolved.');
}
export function standardCycle(now=Date.now()){
 const p=partsAt(now),hour=Math.floor(p.hour/4)*4,nextLocal=new Date(Date.UTC(p.year,p.month-1,p.day,hour+4));
 return {cutoff:localTimeUTC(p.year,p.month,p.day,hour),nextAt:localTimeUTC(nextLocal.getUTCFullYear(),nextLocal.getUTCMonth()+1,nextLocal.getUTCDate(),nextLocal.getUTCHours())};
}
export function createPostbankTasks(central,bank,settings,deps={}){
 const service=createPostbankPayments(central,bank,deps),credit=settings.POSTBANK_CREDIT_ENABLED==='true'?new PostbankCreditEngine(bank,central,deps.authority||createPostbankAuthority(central,{bank}),deps):null;
 const archives=new PostbankStatementArchive(bank,null,{...deps,...statementSettings(settings)});
 return [
  {key:'bank_settlement',slot:now=>standardCycle(now).cutoff,async run(cutoff){
   await reconcilePostbankClans(central,bank);const skip=[];let failed=0,morePayments=false,moreCredit=false;
   for(let i=0;i<40;i++){const result=await service.processQueue({cutoff,skip});failed+=result.failed||0;morePayments=result.attempted===25;skip.push(...result.failedIds||[]);if(result.attempted<25||skip.length>975)break;}
   for(let i=0;i<40;i++){const result=await service.processClaimBatches({cutoff});failed+=result.failed;morePayments=morePayments||result.attempted===25;if(result.failed||result.attempted<25)break;}
   if(credit)for(let i=0;i<40;i++){const result=await credit.process({cutoff});failed+=result.failed||0;moreCredit=result.offered+result.disbursed+result.repaid+result.expired+result.reminded>=25;if(result.failed||result.offered+result.disbursed+result.repaid+result.expired+result.reminded<25)break;}
   return {failed:failed+(morePayments||moreCredit?1:0)};
  }},
  {key:'personal_networth',slot:now=>standardCycle(now).cutoff,run:cutoff=>snapshotPersonalNetworth(bank,cutoff)},
  {key:'standing_instructions',slot:now=>Math.floor(now/60000)*60000,run:()=>new PostbankStandingInstructions(bank,deps.authority||createPostbankAuthority(central,{bank}),deps).process()},
  {key:'staff_payroll',slot:now=>Math.floor(now/60000)*60000,run:()=>new PostbankPayroll(central,bank,deps).process()},
  {key:'tariff_publications',slot:now=>Math.floor(now/60000)*60000,run:()=>new PostbankRatePublications(bank,{...deps,python:settings.POSTBANK_PYTHON,logo:settings.POSTBANK_STATEMENT_LOGO}).process()},
  {key:'statement_index',slot:now=>Math.floor(now/3600000)*3600000,run:()=>archives.seed()},
  {key:'statement_archives',slot:now=>Math.floor(now/60000)*60000,run:()=>archives.process()}
 ];
}
export function startCentralScheduler(central,bank,settings,{extraTasks=[]}={}){
 if(settings.POSTBANK_ENABLED!=='true'||!bank)return()=>{};
 return new CentralScheduler(bank,[...createPostbankTasks(central,bank,settings),...extraTasks]).start();
}
// Compatibility for integrations which still import the original bank worker name.
export const startPostbankQueue=startCentralScheduler;
