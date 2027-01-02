import {randomUUID} from 'node:crypto';import {BankError} from './postbank-service.mjs';import {PACKAGES} from './postbank-catalogue.mjs';import {CREDIT_PRODUCTS} from './postbank-credit-model.mjs';import {canRunScheduler} from './scheduler-authority.mjs';
import {DEFAULT_PAYROLL_POLICY,DEFAULT_PAYROLL_TAX,validatePayrollPolicy,validatePayrollTax} from './postbank-payroll-model.mjs';
export const DEFAULT_TAXES=Object.freeze({vatBps:2100,bankFeeVatBps:0,monthlyAccountTaxMinor:0});
export function defaultBankRates(){return {billingEnabled:false,packages:Object.fromEntries(PACKAGES.map(p=>[p.key,{monthlyMinor:p.monthly,extraMinor:p.extraFee}])),creditAnnualBps:Object.fromEntries(CREDIT_PRODUCTS.map(p=>[p.key,p.annualBps]))};}
export const POLICY_KEYS=['payroll','payroll_tax','bank_rates','taxes'];
export function defaultFinancialPolicy(key){if(key==='payroll')return structuredClone(DEFAULT_PAYROLL_POLICY);if(key==='payroll_tax')return structuredClone(DEFAULT_PAYROLL_TAX);if(key==='taxes')return structuredClone(DEFAULT_TAXES);if(key==='bank_rates')return defaultBankRates();throw new BankError('Unknown financial policy.');}
const integer=(n,max)=>Number.isSafeInteger(n)&&n>=0&&n<=max;
export function validateFinancialPolicy(key,value){
 if(key==='payroll')return validatePayrollPolicy(value);if(key==='payroll_tax')return validatePayrollTax(value);
 if(key==='taxes'){if(!value||Object.keys(value).length!==3||!integer(value.vatBps,10000)||!integer(value.bankFeeVatBps,10000)||!integer(value.monthlyAccountTaxMinor,100000000))throw new BankError('Choose valid game tax rates and a monthly account tax.');return structuredClone(value);}
 if(key==='bank_rates'){
  const baseline=defaultBankRates();if(!value||Object.keys(value).length!==3||typeof value.billingEnabled!=='boolean'||!value.packages||!value.creditAnnualBps||Object.keys(value.packages).length!==PACKAGES.length||Object.keys(value.creditAnnualBps).length!==CREDIT_PRODUCTS.length)throw new BankError('Complete every package and credit rate.');
  for(const p of PACKAGES){const v=value.packages[p.key];if(!v||Object.keys(v).length!==2||!integer(v.monthlyMinor,100000000)||!integer(v.extraMinor,100000000)||['pb_start','pb_civic','pb_public'].includes(p.key)&&(v.monthlyMinor!==0||v.extraMinor!==0))throw new BankError('Start, Civic and Public remain free; other package prices must use whole DM cents.');}
  for(const p of CREDIT_PRODUCTS)if(!integer(value.creditAnnualBps[p.key],10000)||p.group==='grants'&&value.creditAnnualBps[p.key]!==0)throw new BankError('Credit rates must be 0–100%; launch grants remain interest-free.');
  return structuredClone(value);
 }
 throw new BankError('Unknown financial policy.');
}
export async function readFinancialPolicy(db,key){
 const fallback=defaultFinancialPolicy(key),row=await db.first('SELECT policy_json,version,updated_at FROM pb_financial_policies WHERE policy_key=?',[key]);
 const saved=row?JSON.parse(row.policy_json):null;
 // Extend an existing six-package policy without overwriting its agreed prices.
 if(key==='bank_rates'&&saved?.packages&&!Object.hasOwn(saved.packages,'pb_pro')&&Object.keys(saved.packages).length===PACKAGES.length-1&&PACKAGES.filter(p=>p.key!=='pb_pro').every(p=>Object.hasOwn(saved.packages,p.key)))saved.packages.pb_pro=structuredClone(fallback.packages.pb_pro);
 return {key,value:row?validateFinancialPolicy(key,saved):fallback,version:Number(row?.version||0),updatedAt:Number(row?.updated_at||0)};
}
export async function makePublicRatesSnapshot(tx,{id=randomUUID(),now=Date.now()}={}){
 const bank=await readFinancialPolicy(tx,'bank_rates'),tax=await readFinancialPolicy(tx,'taxes'),payroll=await readFinancialPolicy(tx,'payroll_tax');
 return {version:id,publishedAt:now,policyVersions:{bank:bank.version,taxes:tax.version,payrollTax:payroll.version},packages:PACKAGES.map(p=>({key:p.key,name:p.name,instant:p.instant,unlimitedInstant:p.unlimitedInstant===true,transferAmountCap:null,...bank.value.packages[p.key]})),credit:CREDIT_PRODUCTS.map(p=>({key:p.key,name:p.name,annualBps:bank.value.creditAnnualBps[p.key],availability:p.automatic?'Automatic launch grant':p.revolving?'Planned credit line':'Subject to credit review'})),taxes:tax.value,payrollTax:payroll.value,serviceNotices:[bank.value.billingEnabled?'Monthly package charges are processed automatically.':'Monthly package billing is not enabled.', 'Standard transfers settle every four hours in Europe/Brussels. Instant transfers post immediately.', 'Pro includes unlimited instant payments at no per-transfer fee. Transfers have no package amount cap; available funds and payment security apply.', 'Pro personal borrowing ceilings: Personal Loan 75,000 DM; One-Month Advance 7,500 DM; Personal Refinancing 300,000 DM. Credit review and 25% collateral still apply. Launch grants are unchanged.', 'Balance Guard is a configured option; protection and billing remain inactive until that service is enabled.', 'Service compensation posts immediately. Statements are free for every package.']};
}
export async function queueRatesPublication(tx,actorId,now=Date.now()){
 const previous=await tx.first('SELECT created_at FROM pb_rate_publications ORDER BY created_at DESC LIMIT 1 FOR UPDATE');now=Math.max(now,Number(previous?.created_at||0)+1);
 const data=await makePublicRatesSnapshot(tx,{now});await tx.query("INSERT INTO pb_rate_publications(id,data_json,state,created_by,created_at) VALUES(?,?,'pending',?,?)",[data.version,JSON.stringify(data),actorId,now]);return data.version;
}
export class PostbankFinancialPolicies{
 constructor(bank,central,authority,{clock=Date.now}={}){this.db=bank;this.central=central;this.authority=authority;this.clock=clock;}
 async access(user,key){if(!POLICY_KEYS.includes(key))throw new BankError('Unknown financial policy.');const control=await canRunScheduler(this.central,user);if(key!=='bank_rates'&&!control)throw new BankError('Tax and P&O policy management is reserved for the Big Four.',403);if(key==='bank_rates'&&!control){const rights=await this.authority(user);if(!rights.readAdmin||!rights.manageAdmin)throw new BankError('Bank management permission is required.',403);}}
 async get(user,key){await this.access(user,key);return readFinancialPolicy(this.db,key);}
 async save(user,key,input,{revalidate=async()=>user}={}){
  await this.access(user,key);if(!input||Object.keys(input).some(k=>!['requestId','version','value','reason','confirmed'].includes(k))||! /^[a-f0-9]{8}(?:-[a-f0-9]{4}){3}-[a-f0-9]{12}$/i.test(input.requestId||'')||!Number.isSafeInteger(input.version)||input.version<0||input.confirmed!==true||typeof input.reason!=='string'||input.reason.trim().length<5||input.reason.trim().length>200||/[\u0000-\u001f]/.test(input.reason))throw new BankError('Confirm the current policy version, settings and reason.');
  let value;try{value=validateFinancialPolicy(key,input.value);}catch(e){throw new BankError(e.message);}const fingerprint=JSON.stringify([user.id,key,input.version,value,input.reason.trim()]);
  return this.db.transaction(async tx=>{
   // One existing guard row serialises publication snapshots across policy keys.
   await tx.query("INSERT INTO pb_financial_policies(policy_key,policy_json,version,updated_by,updated_at) VALUES('publication_guard','{}',0,?,?) ON DUPLICATE KEY UPDATE policy_key=VALUES(policy_key)",[user.id,this.clock()]);
   await tx.first("SELECT policy_key FROM pb_financial_policies WHERE policy_key='publication_guard' FOR UPDATE");
   const fresh=await revalidate();if(!fresh||fresh.id!==user.id)throw new BankError('Your session changed.',403);await this.access(fresh,key);
   const prior=await tx.first('SELECT actor_id,action,details FROM pb_audit WHERE id=? FOR UPDATE',[input.requestId]);if(prior){if(prior.actor_id!==user.id||prior.action!=='financial_policy_changed'||JSON.parse(prior.details).fingerprint!==fingerprint)throw new BankError('Request reference already used.',409);return {ok:true,replayed:true};}
   const current=await tx.first('SELECT version FROM pb_financial_policies WHERE policy_key=? FOR UPDATE',[key]);if(Number(current?.version||0)!==input.version)throw new BankError('The policy changed. Reload before editing.',409);
   await tx.query('INSERT INTO pb_financial_policies(policy_key,policy_json,version,updated_by,updated_at) VALUES(?,?,?,?,?) ON DUPLICATE KEY UPDATE policy_json=VALUES(policy_json),version=VALUES(version),updated_by=VALUES(updated_by),updated_at=VALUES(updated_at)',[key,JSON.stringify(value),input.version+1,user.id,this.clock()]);
   const publication=key==='payroll'?null:await queueRatesPublication(tx,user.id,this.clock());
   await tx.query('INSERT INTO pb_audit(id,actor_id,action,entity_id,details,created_at) VALUES(?,?,?,NULL,?,?)',[input.requestId,user.id,'financial_policy_changed',JSON.stringify({key,version:input.version+1,fingerprint,reason:input.reason.trim(),publication}),this.clock()]);return {ok:true,replayed:false,version:input.version+1,publication};
  });
 }
}
