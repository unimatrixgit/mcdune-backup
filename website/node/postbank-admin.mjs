import {pendingCredit} from "./postbank-pending-credit.mjs";
import {REGISTRY_ACTOR} from './postbank-registry.mjs';
import {personnelLabel} from './personnel-numbers.mjs';
import {payrollOrderId} from './postbank-payroll.mjs';
import {canRunScheduler} from './scheduler-authority.mjs';
import {PostbankPayments} from './postbank-payments.mjs';
import {randomUUID,createHash} from 'node:crypto';
import {BankError} from './postbank-service.mjs';
import {money,minorAmount,validBankNumber} from './postbank-catalogue.mjs';
const taxRecipientSQL='SELECT a.*,e.id entity_id,e.active entity_active,e.display_name holder,p.state package_state FROM pb_accounts a LEFT JOIN pb_clients c ON c.client_number=a.client_number LEFT JOIN pb_entities e ON e.id=c.entity_id LEFT JOIN pb_packages p ON p.id=a.package_id';
const canReceiveTax=a=>a&&a.state==='active'&&a.type_code!=='106'&&a.system_key!=='sys_tax_treasury'&&(a.system_key?['sys_web_treasury','sys_game_treasury','sys_bank_capital_issuer'].includes(a.system_key):Number(a.entity_active)===1&&a.package_state==='active');
const treasuryKeys=['sys_web_treasury','sys_game_treasury','sys_tax_treasury','sys_service_compensation'];
// The issuance mandate belongs to this central account, never to a rank or display name.
export const RESERVE_OWNER_ID='f3ffda37-01e4-41ea-b89d-fbeda82e453e';
const uuid=s=>typeof s==='string'&&/^[a-f0-9]{8}(?:-[a-f0-9]{4}){3}-[a-f0-9]{12}$/i.test(s);
const entityBase='FROM pb_entities e LEFT JOIN pb_clients c ON c.entity_id=e.id LEFT JOIN pb_activations act ON act.entity_id=e.id LEFT JOIN pb_packages p ON p.id=act.package_id';
const escapeLike=s=>'%'+s.replace(/[!%_]/g,c=>'!'+c)+'%';
export class PostbankAdmin{
 constructor(db,central,authority,{clock=Date.now}={}){this.db=db;this.central=central;this.authority=authority;this.clock=clock;}
 async access(user,manage=false){const c=await this.authority(user);if(!c.readAdmin||manage&&!c.manageAdmin)throw new BankError(manage?'Bank management permission is required.':'Bank administration view permission is required.',403);return c;}
 async reserveAccess(user){if(user?.id!==RESERVE_OWNER_ID)throw new BankError('Only the designated reserve owner may issue a government grant.',403);await this.access(user,true);}
 async taxOverview(user){const rights=await this.access(user);const account=await this.db.first("SELECT id,account_number,display_name,balance_minor,reserved_minor,state FROM pb_accounts WHERE system_key='sys_tax_treasury'");if(!account)throw new BankError('The tax treasury is not available.',503);return {account:{id:String(account.id),number:account.account_number,name:account.display_name,balance:money(account.balance_minor),available:money(BigInt(account.balance_minor)-BigInt(account.reserved_minor)),state:account.state},canManage:!!rights.manageAdmin};}
 async taxRecipients(user,query){
  await this.access(user,true);if(typeof query!=='string'||query.trim().length<3||query.trim().length>80)throw new BankError('Enter at least three characters of a name, or a full account number.');
  const number=query.replace(/\s/g,'').toUpperCase();let where,args;
  if(/^DR[\d ]+$/i.test(query.trim())){if(!validBankNumber(number))throw new BankError('Enter a valid complete account number.');where='a.account_number=?';args=[number];}
  else{where="(e.display_name LIKE ? ESCAPE '!' OR a.display_name LIKE ? ESCAPE '!')";args=[escapeLike(query.trim()),escapeLike(query.trim())];}
  const rows=await this.db.query(taxRecipientSQL+' WHERE '+where+" AND a.state='active' ORDER BY a.display_name,a.id LIMIT 40",args);
  return {recipients:rows.filter(canReceiveTax).slice(0,10).map(a=>({number:a.account_number,name:a.holder||a.display_name,accountName:a.display_name}))};
 }
 async taxPayment(user,input,{revalidate=async()=>user}={}){
  await this.access(user,true);if(!input||Object.keys(input).some(k=>!['requestId','targetNumber','amount','reference','confirmed'].includes(k))||!uuid(input.requestId)||input.confirmed!==true||typeof input.reference!=='string'||!input.reference.trim()||input.reference.trim().length>140||/[\u0000-\u001f]/.test(input.reference))throw new BankError('Verify a beneficiary, amount and payment reference, then confirm.');
  const number=typeof input.targetNumber==='string'?input.targetNumber.replace(/\s/g,'').toUpperCase():'';if(!validBankNumber(number))throw new BankError('Choose a valid beneficiary account.');
  let amount;try{amount=minorAmount(input.amount);}catch(e){throw new BankError(e.message);}
  const target=await this.db.first(taxRecipientSQL+' WHERE a.account_number=?',[number]);if(!canReceiveTax(target))throw new BankError('This beneficiary cannot receive a tax treasury payment.',409);
  const reference=input.reference.trim(),fingerprint=createHash('sha256').update(JSON.stringify([user.id,number,String(amount),reference,'tax_payment'])).digest('hex');
  return this.db.transaction(async tx=>{
   if(target.entity_id)await tx.first('SELECT id FROM pb_entities WHERE id=? FOR UPDATE',[target.entity_id]);
   const rows=await tx.query(taxRecipientSQL+' WHERE a.system_key=? OR a.id=? ORDER BY a.id FOR UPDATE',['sys_tax_treasury',target.id]);
   const source=rows.find(a=>a.system_key==='sys_tax_treasury'),credit=rows.find(a=>String(a.id)===String(target.id));
   const fresh=await revalidate();if(!fresh||fresh.id!==user.id)throw new BankError('Your session changed.',403);await this.access(fresh,true);
   const previous=await tx.first('SELECT * FROM pb_orders WHERE id=?',[input.requestId]);if(previous){if(previous.actor_id!==user.id||previous.fingerprint!==fingerprint)throw new BankError('This payment reference was already used for another instruction.',409);return {ok:true,replayed:true,paymentId:previous.id,state:previous.state};}
   if(!source||source.state!=='active'||!canReceiveTax(credit)||String(source.id)===String(credit.id))throw new BankError('The tax treasury or beneficiary is no longer available.',409);
   if(BigInt(source.balance_minor)-BigInt(source.reserved_minor)<amount||BigInt(credit.balance_minor)+amount>9223372036854775807n)throw new BankError('Insufficient available funds or beneficiary balance limit reached.',409);
   const now=this.clock();await tx.query('INSERT INTO pb_orders(id,actor_id,source_id,target_id,fingerprint,amount_minor,memo,mode,state,created_at) VALUES(?,?,?,?,?,?,?,?,?,?)',[input.requestId,user.id,source.id,credit.id,fingerprint,String(amount),reference,'tax','queued',now]);
   await new PostbankPayments(this.db,this.authority,{clock:this.clock}).post(tx,{id:input.requestId,actor_id:user.id,amount_minor:String(amount)},{...source,entity_id:null},credit,false);
   await tx.query('INSERT INTO pb_audit(id,actor_id,action,entity_id,details,created_at) VALUES(?,?,?,?,?,?)',[randomUUID(),user.id,'tax_treasury_payment',credit.entity_id||null,JSON.stringify({paymentId:input.requestId,from:source.account_number,to:credit.account_number,reason:reference}),now]);return {ok:true,replayed:false,paymentId:input.requestId,state:'posted'};
  });
 }
 async issueGrant(user,input,{revalidate=async()=>user}={}){
  await this.reserveAccess(user);
  if(!input||Object.keys(input).some(k=>!['requestId','amount','reference','confirmed'].includes(k))||!uuid(input.requestId)||input.confirmed!==true||typeof input.reference!=='string'||!input.reference.trim()||input.reference.trim().length>100||/[\u0000-\u001f]/.test(input.reference))throw new BankError('Enter an amount and reference, then confirm this government grant.');
  let amount;try{amount=minorAmount(input.amount);}catch(e){throw new BankError(e.message);}
  const reference=('Donation from the Grand Nagus'+(input.reference.trim()?' — '+input.reference.trim():'')),fingerprint=createHash('sha256').update(JSON.stringify([user.id,String(amount),reference,'government_grant'])).digest('hex');
  return this.db.transaction(async tx=>{
   const rows=await tx.query('SELECT * FROM pb_accounts WHERE system_key IN (?,?) ORDER BY id FOR UPDATE',['sys_bank_capital_issuer','sys_tax_treasury']);
   const source=rows.find(a=>a.system_key==='sys_bank_capital_issuer'),target=rows.find(a=>a.system_key==='sys_tax_treasury');
   if(![source,target].every(a=>a&&a.type_code==='979'&&a.state==='active'))throw new BankError('The reserve or tax treasury is not available.',409);
   const fresh=await revalidate();if(!fresh||fresh.id!==user.id)throw new BankError('Your session changed.',403);await this.reserveAccess(fresh);
   const previous=await tx.first('SELECT * FROM pb_orders WHERE id=?',[input.requestId]);
   if(previous){if(previous.actor_id!==user.id||previous.fingerprint!==fingerprint)throw new BankError('This grant reference was already used for another instruction.',409);return {ok:true,replayed:true,paymentId:previous.id,state:previous.state};}
   const debit=BigInt(source.balance_minor)-amount,credit=BigInt(target.balance_minor)+amount;
   if(debit< -9223372036854775808n||credit>9223372036854775807n)throw new BankError('The account balance limit would be exceeded.',409);
   const now=this.clock();
   await tx.query('INSERT INTO pb_orders(id,actor_id,source_id,target_id,fingerprint,amount_minor,memo,mode,state,created_at,posted_at) VALUES(?,?,?,?,?,?,?,?,?,?,?)',[input.requestId,user.id,source.id,target.id,fingerprint,String(amount),reference,'grant','posted',now,now]);
   await tx.query('UPDATE pb_accounts SET balance_minor=? WHERE id=?',[String(debit),source.id]);await tx.query('UPDATE pb_accounts SET balance_minor=? WHERE id=?',[String(credit),target.id]);
   for(const [account,value,balance]of [[source,-amount,debit],[target,amount,credit]])await tx.query('INSERT INTO pb_entries(order_id,account_id,amount_minor,balance_after_minor,created_at) VALUES(?,?,?,?,?)',[input.requestId,account.id,String(value),String(balance),now]);
   await tx.query('INSERT INTO pb_audit(id,actor_id,action,entity_id,details,created_at) VALUES(?,?,?,NULL,?,?)',[randomUUID(),user.id,'government_grant_issued',JSON.stringify({paymentId:input.requestId,from:source.account_number,to:target.account_number,amountDM:money(amount),reason:reference}),now]);
   return {ok:true,replayed:false,paymentId:input.requestId,state:'posted'};
  });
 }
 filter(input){const q=input.q||'',page=Number(input.page||1),kind=input.kind||'';if(typeof q!=='string'||q.length>80||!Number.isInteger(page)||page<1||page>9999||kind&&!['person','clan','company','house','office','staff'].includes(kind))throw new BankError('Choose valid bank register filters.');return {q:q.trim(),page,kind};}
 async overview(user){const c=await this.access(user),clients=await this.db.first('SELECT COUNT(*) n FROM pb_clients'),accounts=await this.db.first('SELECT COUNT(*) n,COALESCE(SUM(balance_minor),0) total,COALESCE(SUM(reserved_minor),0) held FROM pb_accounts WHERE system_key IS NULL'),pending=await this.db.first("SELECT COUNT(*) n FROM pb_orders WHERE state='queued'");return {clients:Number(clients.n),accounts:Number(accounts.n),balances:money(accounts.total),reserved:money(accounts.held),pendingPayments:Number(pending.n),permissions:{canManage:c.manageAdmin,canCompensate:!!(c.manageAdmin||c.manageClients),canIssueReserve:user.id===RESERVE_OWNER_ID&&!!c.manageAdmin}};}
 async entities(user,input={},corporate=false){await this.access(user);const {q,page,kind}=this.filter(input);if(corporate&&kind&&!['clan','company'].includes(kind))throw new BankError('Select a corporate entity type.');const where=['1=1'],args=[];if(corporate)where.push("e.kind IN ('clan','company')");if(kind){where.push('e.kind=?');args.push(kind);}if(q){where.push("(e.display_name LIKE ? ESCAPE '!' OR c.client_number LIKE ? ESCAPE '!')");args.push(escapeLike(q),escapeLike(q));}
  const rows=await this.db.query('SELECT e.id,e.kind,e.display_name,e.active,c.client_number,p.package_key,p.monthly_minor,(SELECT COUNT(*) FROM pb_accounts a WHERE a.client_number=c.client_number) account_count,(SELECT COALESCE(SUM(a.balance_minor-a.reserved_minor),0) FROM pb_accounts a WHERE a.client_number=c.client_number) available '+entityBase+' WHERE '+where.join(' AND ')+' ORDER BY e.display_name,e.id LIMIT 26 OFFSET '+((page-1)*25),args);
  return {records:rows.slice(0,25).map(r=>({id:r.id,kind:r.kind,name:r.display_name,clientNumber:r.client_number,state:Number(r.active)===0?'paused':r.client_number?'active':'not_activated',packageKey:r.package_key,monthly:r.monthly_minor===null?null:money(r.monthly_minor),accountCount:Number(r.account_count),available:r.client_number?money(r.available):null})),hasMore:rows.length>25,page};
 }
 async accounts(user,entityId){await this.access(user);if(!uuid(entityId))throw new BankError('Select a valid banking entity.');const rows=await this.db.query('SELECT a.id,a.account_number,a.display_name,a.type_code,a.balance_minor,a.reserved_minor,a.state,c.client_number,e.active entity_active FROM pb_accounts a JOIN pb_clients c ON c.client_number=a.client_number JOIN pb_entities e ON e.id=c.entity_id WHERE c.entity_id=? ORDER BY a.id',[entityId]);return {accounts:rows.map(a=>({id:String(a.id),number:a.account_number,name:a.display_name,type:a.type_code,balance:money(a.balance_minor),reserved:money(a.reserved_minor),available:money(BigInt(a.balance_minor)-BigInt(a.reserved_minor)),state:Number(a.entity_active)===0?'paused':a.state,clientNumber:a.client_number}))};}
 async treasuries(user,input={}){await this.access(user);const {q,page}=this.filter(input),args=[],where=["a.type_code='979'"];if(q){where.push("(a.display_name LIKE ? ESCAPE '!' OR a.account_number LIKE ? ESCAPE '!' OR e.display_name LIKE ? ESCAPE '!')");args.push(...Array(3).fill(escapeLike(q)));}const rows=await this.db.query('SELECT a.*,e.display_name holder FROM pb_accounts a LEFT JOIN pb_clients c ON c.client_number=a.client_number LEFT JOIN pb_entities e ON e.id=c.entity_id WHERE '+where.join(' AND ')+' ORDER BY CASE WHEN a.system_key IS NULL THEN 0 ELSE 1 END,a.display_name,a.id LIMIT 26 OFFSET '+((page-1)*25),args);return {records:rows.slice(0,25).map(a=>({id:String(a.id),name:a.display_name,holder:a.holder||'Bank system',number:a.account_number,balance:money(a.balance_minor),reserved:money(a.reserved_minor),available:money(BigInt(a.balance_minor)-BigInt(a.reserved_minor)),state:a.state,system:!!a.system_key,payroll:a.system_key==='sys_payroll_po',unlimited:a.system_key==='sys_payroll_po',gameLinked:a.system_key==='sys_game_treasury'?false:null,canTransfer:treasuryKeys.includes(a.system_key),readOnly:true})),hasMore:rows.length>25,page};}
 async actors(ids){if(!ids.length)return new Map();const rows=(await this.central.prepare('SELECT id,username FROM site_accounts WHERE id IN ('+ids.map(()=>'?').join(',')+')').bind(...ids).all()).results||[],numbers=(await this.central.prepare('SELECT user_id,personnel_number FROM directory_personnel WHERE user_id IN ('+ids.map(()=>'?').join(',')+')').bind(...ids).all()).results||[],labels=new Map(numbers.map(a=>[a.user_id,personnelLabel(a.personnel_number)]));return new Map(rows.map(a=>[a.id,a.username+(labels.get(a.id)?' · '+labels.get(a.id):'')]));}
 async treasuryTransfer(user,input,{revalidate=async()=>user}={}){
  await this.access(user,true);
  if(!input||Object.keys(input).some(k=>!['requestId','sourceAccount','targetAccount','amount','reference','confirmed'].includes(k))||!uuid(input.requestId)||![input.sourceAccount,input.targetAccount].every(s=>typeof s==='string'&&/^\d{1,12}$/.test(s))||input.sourceAccount===input.targetAccount||input.confirmed!==true||typeof input.reference!=='string'||!input.reference.trim()||input.reference.trim().length>140||/[\u0000-\u001f]/.test(input.reference))throw new BankError('Select two different treasury accounts, an amount and a reference, then confirm.');
  let amount;try{amount=minorAmount(input.amount);}catch(e){throw new BankError(e.message);}
  const reference=input.reference.trim(),fingerprint=createHash('sha256').update(JSON.stringify([user.id,input.sourceAccount,input.targetAccount,String(amount),reference,'treasury'])).digest('hex');
  return this.db.transaction(async tx=>{
   const rows=await tx.query('SELECT * FROM pb_accounts WHERE id IN (?,?) ORDER BY id FOR UPDATE',[input.sourceAccount,input.targetAccount]);
   const source=rows.find(a=>String(a.id)===input.sourceAccount),target=rows.find(a=>String(a.id)===input.targetAccount);
   if(![source,target].every(a=>a&&a.type_code==='979'&&a.state==='active'&&treasuryKeys.includes(a.system_key)))throw new BankError('Only the website bank, in-game reserve and tax treasury may use this form. P&O is excluded.',403);
   const fresh=await revalidate();if(!fresh||fresh.id!==user.id)throw new BankError('Your session changed.',403);await this.access(fresh,true);
   const previous=await tx.first('SELECT * FROM pb_orders WHERE id=?',[input.requestId]);
   if(previous){if(previous.actor_id!==user.id||previous.fingerprint!==fingerprint)throw new BankError('This request reference has already been used.',409);return {ok:true,replayed:true,paymentId:previous.id,state:previous.state};}
   if(BigInt(source.balance_minor)-BigInt(source.reserved_minor)<amount||BigInt(target.balance_minor)+amount>9223372036854775807n)throw new BankError('Insufficient available funds or beneficiary balance limit reached.',409);
   const now=this.clock();await tx.query('INSERT INTO pb_orders(id,actor_id,source_id,target_id,fingerprint,amount_minor,memo,mode,state,created_at) VALUES(?,?,?,?,?,?,?,?,?,?)',[input.requestId,user.id,source.id,target.id,fingerprint,String(amount),reference,'system','queued',now]);
   const payments=new PostbankPayments(this.db,this.authority,{clock:this.clock});await payments.post(tx,{id:input.requestId,actor_id:user.id,amount_minor:String(amount)},{...source,entity_id:null},target,false);
   await tx.query('INSERT INTO pb_audit(id,actor_id,action,entity_id,details,created_at) VALUES(?,?,?,NULL,?,?)',[randomUUID(),user.id,'treasury_transfer',JSON.stringify({paymentId:input.requestId,from:source.account_number,to:target.account_number}),now]);
   return {ok:true,replayed:false,paymentId:input.requestId,state:'posted'};
  });
 }
 async audit(user,input={}){await this.access(user);const {q,page}=this.filter(input),args=q?[escapeLike(q),escapeLike(q)]:[],rows=await this.db.query('SELECT a.*,e.display_name entity_name FROM pb_audit a LEFT JOIN pb_entities e ON e.id=a.entity_id'+(q?" WHERE a.action LIKE ? ESCAPE '!' OR e.display_name LIKE ? ESCAPE '!'":'')+' ORDER BY a.created_at DESC,a.id DESC LIMIT 26 OFFSET '+((page-1)*25),args),names=await this.actors([...new Set(rows.slice(0,25).map(r=>r.actor_id))]);
  const visible=['packageKey','from','to','packageId','requestId','paymentId','accountId','balanceGuard','monthlyMinor','state','reason','batch','perAccountDM','totalDM','resetRequiredOnFinalDeployment','performedBy','originalPaymentId','funding','amountDM'];return {records:rows.slice(0,25).map(r=>{let raw={};try{raw=JSON.parse(r.details);}catch{}return {id:r.id,createdAt:Number(r.created_at),actor:r.actor_id===REGISTRY_ACTOR?'Bank registry synchroniser':names.get(r.actor_id)||'Former account',entity:r.entity_name||'Bank service',action:r.action,details:Object.fromEntries(visible.filter(k=>Object.hasOwn(raw,k)).map(k=>[k,raw[k]]))};}),hasMore:rows.length>25,page};
 }
 async pending(user,input={}){const c=await this.access(user),{page}=this.filter(input);const rows=await this.db.query("SELECT o.id,o.actor_id,o.amount_minor,o.memo,o.created_at,s.account_number source_number,t.account_number target_number,es.display_name source_name,et.display_name target_name FROM pb_orders o JOIN pb_accounts s ON s.id=o.source_id JOIN pb_clients cs ON cs.client_number=s.client_number JOIN pb_entities es ON es.id=cs.entity_id JOIN pb_accounts t ON t.id=o.target_id JOIN pb_clients ct ON ct.client_number=t.client_number JOIN pb_entities et ON et.id=ct.entity_id WHERE o.state='queued' AND o.mode='standard' ORDER BY o.created_at,o.id LIMIT 26 OFFSET "+((page-1)*25)),names=await this.actors([...new Set(rows.slice(0,25).map(r=>r.actor_id))]),credit=await pendingCredit(this.db,{page,now:this.clock()});return {creditRecords:credit.records,records:rows.slice(0,25).map(r=>({paymentId:r.id,actor:r.actor_id===REGISTRY_ACTOR?'Bank registry synchroniser':names.get(r.actor_id)||'Former account',reference:r.memo,amount:money(r.amount_minor),createdAt:Number(r.created_at),from:{name:r.source_name,number:r.source_number},to:{name:r.target_name,number:r.target_number}})),canManage:c.manageAdmin,hasMore:rows.length>25||credit.hasMore,page};}
 // Staff-only attribution comes from the stored authoriser, never the account label.
 async attributeActivity(result,orders=null,user=null){
  if(!result.records.length)return result;const ids=result.records.map(r=>r.paymentId),rows=orders||await this.db.query('SELECT id,actor_id FROM pb_orders WHERE id IN ('+ids.map(()=>'?').join(',')+')',ids),actors=new Map(rows.map(r=>[r.id,r.actor_id])),names=await this.actors([...new Set(rows.map(r=>r.actor_id).filter(Boolean))]);
  const output={...result,records:result.records.map(r=>{const id=actors.get(r.paymentId);return {...r,doneBy:id===REGISTRY_ACTOR?(r.mode==='payroll'?'P&O automated payroll':'Bank registry synchroniser'):names.get(id)||(id==='system'?'System':'Not recorded')};})};
  if(user&&output.records.some(r=>r.mode==='payroll')&&await canRunScheduler(this.central,user)){
   const periods=[...new Set(output.records.filter(r=>r.mode==='payroll').map(r=>/^P&O (\d{4}-\d{2})/.exec(r.reference)?.[1]).filter(Boolean))];
   if(periods.length){const slips=await this.db.query('SELECT period,actor_id,details_json FROM pb_payroll_payslips WHERE period IN ('+periods.map(()=>'?').join(',')+') LIMIT 2000',periods),people=await this.actors([...new Set(slips.map(s=>s.actor_id))]),byOrder=new Map();
    for(const row of slips){const s=JSON.parse(row.details_json);for(const leg of ['employer funding','net salary','social and income tax'])byOrder.set(payrollOrderId(row.period,row.actor_id,leg),{person:people.get(row.actor_id)||'Former account',leg,net:money(s.net),gross:money(s.gross),employeeSocial:money(s.employeeSocial),incomeTax:money(s.incomeTax),employerSocial:money(s.employerSocial),government:money(s.government),employerCost:money(s.employerCost)});}
    output.records=output.records.map(r=>byOrder.has(r.paymentId)?{...r,payroll:byOrder.get(r.paymentId)}:r);
   }
  }
  return output;
 }
 async activity(user,{accountId,page=1}={}){await this.access(user);if(typeof accountId!=='string'||!/^\d{1,12}$/.test(accountId))throw new BankError('Select a valid bank account.');const row=await this.db.first('SELECT c.entity_id,a.system_key FROM pb_accounts a LEFT JOIN pb_clients c ON c.client_number=a.client_number WHERE a.id=?',[accountId]);if(!row)throw new BankError('Bank account not found.',404);
  if(row.system_key){const n=Number(page);if(!Number.isInteger(n)||n<1||n>10000)throw new BankError('Choose a valid transaction page.');const rows=await this.db.query('SELECT o.*,l.amount_minor entry_amount,l.balance_after_minor,s.account_number source_number,t.account_number target_number,CASE WHEN o.mode=\'grant\' AND s.system_key=\'sys_bank_capital_issuer\' THEN \'Grand Nagus\' ELSE COALESCE(es.display_name,s.display_name) END source_name,COALESCE(et.display_name,t.display_name) target_name FROM pb_entries l JOIN pb_orders o ON o.id=l.order_id JOIN pb_accounts s ON s.id=o.source_id LEFT JOIN pb_clients cs ON cs.client_number=s.client_number LEFT JOIN pb_entities es ON es.id=cs.entity_id JOIN pb_accounts t ON t.id=o.target_id LEFT JOIN pb_clients ct ON ct.client_number=t.client_number LEFT JOIN pb_entities et ON et.id=ct.entity_id WHERE l.account_id=? AND l.created_at>=? ORDER BY l.created_at DESC,l.id DESC LIMIT 26 OFFSET '+((n-1)*25),[accountId,this.clock()-30*86400000]);return this.attributeActivity({records:rows.slice(0,25).map(o=>({paymentId:o.id,state:o.state,amount:money(BigInt(o.amount_minor)<0n?-BigInt(o.amount_minor):BigInt(o.amount_minor)),reference:o.memo,mode:o.mode,createdAt:Number(o.created_at),from:{name:o.source_name,number:o.source_number},to:{name:o.target_name,number:o.target_number},direction:BigInt(o.entry_amount)<0n?'debit':'credit',balanceAfter:money(o.balance_after_minor)})),hasMore:rows.length>25,page:n},rows.slice(0,25),user);}
  const reader=new PostbankPayments(this.db,async()=>({entities:[{id:row.entity_id,canView:true}],readAdmin:true,manageAdmin:false}),{clock:this.clock});return this.attributeActivity(await reader.activity(user,{accountId,page:Number(page)}));}
 async cancel(user,input,{revalidate=async()=>user}={}){
  await this.access(user,true);if(!input||Object.keys(input).some(k=>!['requestId','paymentId','reason','confirmed'].includes(k))||!uuid(input.requestId)||!uuid(input.paymentId)||input.confirmed!==true||typeof input.reason!=='string'||input.reason.trim().length<5||input.reason.trim().length>120||/[\u0000-\u001f]/.test(input.reason))throw new BankError('Confirm the cancellation and give a reason of 5–120 characters.');
  return this.db.transaction(async tx=>{
   const info=await tx.first('SELECT source_id,target_id FROM pb_orders WHERE id=?',[input.paymentId]);if(!info)throw new BankError('Payment not found.',404);
   const refs=await tx.query('SELECT a.id AS account_id,c.entity_id FROM pb_accounts a JOIN pb_clients c ON c.client_number=a.client_number WHERE a.id IN (?,?) ORDER BY c.entity_id',[info.source_id,info.target_id]);for(const id of [...new Set(refs.map(r=>r.entity_id))].sort())await tx.first('SELECT id FROM pb_entities WHERE id=? FOR UPDATE',[id]);
   const order=await tx.first('SELECT * FROM pb_orders WHERE id=? FOR UPDATE',[input.paymentId]);if(order.state==='rejected')return {ok:true,replayed:true,state:'rejected'};if(order.state!=='queued'||order.mode!=='standard')throw new BankError('Only a queued standard payment can be cancelled. Posted payments cannot be reversed here.',409);
   const previous=await tx.first('SELECT id FROM pb_audit WHERE id=?',[input.requestId]);if(previous)throw new BankError('This request reference has already been used.',409);
   const source=await tx.first('SELECT id,reserved_minor FROM pb_accounts WHERE id=? FOR UPDATE',[order.source_id]);if(!source||BigInt(source.reserved_minor)<BigInt(order.amount_minor))throw new BankError('This reservation needs reconciliation before cancellation.',409);
   const fresh=await revalidate();if(!fresh||fresh.id!==user.id)throw new BankError('Your session changed. Cancellation was not confirmed.',409);await this.access(fresh,true);
   await tx.query('UPDATE pb_accounts SET reserved_minor=reserved_minor-? WHERE id=?',[String(order.amount_minor),source.id]);
   const reason=input.reason.trim();await tx.query("UPDATE pb_orders SET state='rejected',failure=? WHERE id=?",['Cancelled by bank administration: '+reason,order.id]);
   await tx.query('INSERT INTO pb_audit(id,actor_id,action,entity_id,details,created_at) VALUES(?,?,?,?,?,?)',[input.requestId,user.id,'transfer_cancelled',refs.find(r=>String(r.account_id)===String(order.source_id))?.entity_id||null,JSON.stringify({paymentId:order.id,reason}),this.clock()]);return {ok:true,replayed:false,state:'rejected'};
  });
 }
}


