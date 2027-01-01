import {fileURLToPath} from 'node:url';import {resolve} from 'node:path';
import {openDatabase} from '../node/mysql.mjs';import {openPostbankDatabase} from '../node/postbank-db.mjs';
import {canRunScheduler} from '../node/scheduler-authority.mjs';import {PostbankPayroll} from '../node/postbank-payroll.mjs';
import {PostbankFinancialPolicies} from '../node/postbank-financial-policy.mjs';import {createPostbankAuthority} from '../node/postbank-authority.mjs';
import {randomUUID} from 'node:crypto';
import {ensureRatesPublication,PostbankRatePublications} from '../node/postbank-rate-publications.mjs';
if(process.argv[1]&&fileURLToPath(import.meta.url)===resolve(process.argv[1])){
 const central=await openDatabase(process.env),bank=await openPostbankDatabase(process.env);
 try{
  const user={id:process.argv.find(a=>a.startsWith('--actor='))?.slice(8)};
  if(!bank||!await canRunScheduler(central,user))throw Error('Current Big Four or deployment service control is required.');
  const payroll=new PostbankPayroll(central,bank),preview=await payroll.overview();
  if(!process.argv.includes('--apply'))console.log(JSON.stringify({plan:true,eligibleStaff:preview.eligibleCount,enabled:preview.policy.value.enabled,payDay:preview.policy.value.payDay,missingAccountPackage:'pb_start',missingAccountType:'108'}));
  else{
   const publication=await ensureRatesPublication(bank,user.id),publisher=new PostbankRatePublications(bank,{python:process.env.POSTBANK_PYTHON,logo:process.env.POSTBANK_STATEMENT_LOGO});
   for(let i=0;i<20;i++){const row=await bank.first('SELECT state FROM pb_rate_publications WHERE id=?',[publication]);if(row?.state==='ready')break;const result=await publisher.process();if(result.failed||!result.generated)throw Error('The tariff publication must be ready before payroll rollout. Retry after checking the publication worker.');}
   if((await bank.first('SELECT state FROM pb_rate_publications WHERE id=?',[publication]))?.state!=='ready')throw Error('Tariff publication is not ready.');
   if(!preview.policy.value.enabled)await new PostbankFinancialPolicies(bank,central,createPostbankAuthority(central,{bank})).save(user,'payroll',{requestId:randomUUID(),version:preview.policy.version,value:{...preview.policy.value,enabled:true},reason:'Owner-authorised P&O rollout and initial payroll tick',confirmed:true});
   console.log(JSON.stringify(await payroll.process({rollout:true})));
  }
 }finally{await bank?.close();await central.close();}
}
