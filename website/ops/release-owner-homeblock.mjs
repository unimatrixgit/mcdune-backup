import {readFile,writeFile,mkdir,realpath,lstat} from 'node:fs/promises';
import {fileURLToPath,pathToFileURL} from 'node:url';
import {resolve} from 'node:path';
import mysql from 'mysql2/promise';
import {ownerHomeBlockPlan,applyOwnerHomeBlockRelease} from '../node/owner-homeblock-release.mjs';
import {createOrganisationKeys} from '../node/organisation-keys.mjs';
import {createCodexEditions} from '../node/codex-editions.mjs';
import {currentCodexEdition} from '../node/organisation-key-service.mjs';
async function main(){
 const args=process.argv.slice(2),value=name=>args.find(a=>a.startsWith('--'+name+'='))?.slice(name.length+3),source=value('source'),requestId=value('request-id'),kind=value('kind')||'clan';
 if(!['clan','company'].includes(kind)||!/^[a-f0-9]{40}$/.test(source||'')||!/^[a-f0-9]{8}(?:-[a-f0-9]{4}){3}-[a-f0-9]{12}$/i.test(requestId||'')||args.some(a=>a!=='--apply'&&!/^--(?:source|request-id|kind)=/.test(a)))throw Error('Reviewed source, clan/company kind and stable operation UUID required');
 const release=await realpath(fileURLToPath(new URL('..',import.meta.url)));if(!release.endsWith('/releases/ci-'+source))throw Error('Run the exact immutable reviewed release helper');
 process.loadEnvFile('/home/dunerealms/.config/dunerealms.env');const e=process.env;
 const c=await mysql.createConnection({host:e.DB_HOST||'127.0.0.1',port:Number(e.DB_PORT||3306),user:e.DB_USER,password:e.DB_PASSWORD,database:e.DB_NAME,multipleStatements:false});let active=false;
 const db={query:async(sql,v=[])=> (await c.execute(sql,v))[0],async first(sql,v=[]){return (await this.query(sql,v))[0]||null;},async transaction(work){if(active)throw Error('Nested key transaction refused');await c.beginTransaction();active=true;try{const result=await work(db);await c.commit();return result;}catch(error){await c.rollback();throw error;}finally{active=false;}}};
 db.prepare=sql=>{let values=[];return {bind(...v){values=v;return this;},first:()=>db.first(sql,values),all:async()=>({results:await db.query(sql,values)})};};
 try{
  const directory=resolve('/var/lib/dunerealms-operations/owner-homeblock'),state=resolve(directory,requestId+'.json');let prior;
  try{const st=await lstat(state);if(!st.isFile()||st.isSymbolicLink())throw Error('Invalid operation journal');prior=JSON.parse(await readFile(state,'utf8'));}catch(error){if(error.code!=='ENOENT')throw error;}
  const plan=prior?.plan||await ownerHomeBlockPlan(db,kind);
  if(prior&&(prior.requestId!==requestId||prior.source!==source)||(plan.kind||'clan')!==kind)throw Error('Operation journal binding mismatch');
  const summary={source,requestId,kind,organisation:plan.clanName||plan.companyName,revision:plan.revision,feeMinor:0,financialWrites:false};
  if(!args.includes('--apply')){console.log(JSON.stringify({applied:false,...summary}));return;}
  await mkdir(directory,{recursive:true,mode:0o700});if(await realpath(directory)!==directory)throw Error('Noncanonical operation directory');
  if(!prior)await writeFile(state,JSON.stringify({source,requestId,plan}),{flag:'wx',mode:0o600});
  let secret=e.ORGANISATION_KEY_SECRET;
  if(!secret){const path=e.ORGANISATION_KEY_FILE||'/home/dunerealms/.config/organisation-keys.key',st=await lstat(path);if(!st.isFile()||st.isSymbolicLink()||(st.mode&0o077)!==0)throw Error('Existing private key file required');secret=(await readFile(path,'utf8')).trim();}
  const edition=await currentCodexEdition(db,e),editions=createCodexEditions(db,{edition});
  const keys=createOrganisationKeys(db,{secret,editions,foundingScope:edition.stage==='beta'?'beta-1':'original'});
  const result=await applyOwnerHomeBlockRelease(db,keys,plan,{requestId});console.log(JSON.stringify({...summary,...result,applied:true}));
 }finally{await c.end();}
}
if(process.argv[1]&&import.meta.url===pathToFileURL(await realpath(resolve(process.argv[1]))).href)await main();
