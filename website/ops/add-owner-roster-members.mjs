import {readFile,writeFile,mkdir,realpath} from 'node:fs/promises';
import {fileURLToPath,pathToFileURL} from 'node:url';
import {resolve} from 'node:path';
import mysql from 'mysql2/promise';
import {ownerRosterPlan,applyOwnerRosterAdditions} from '../node/owner-roster-additions.mjs';

async function main(){
 const args=process.argv.slice(2),value=name=>args.find(a=>a.startsWith('--'+name+'='))?.slice(name.length+3),source=value('source'),requestId=value('request-id'),targets=(value('targets')||'').split(',');
 if(!/^[a-f0-9]{40}$/.test(source||'')||args.some(a=>a!=='--apply'&&!/^--(?:source|request-id|targets)=/.test(a)))throw Error('Reviewed source, stable request ID and explicit registered usernames required');
 const release=await realpath(fileURLToPath(new URL('..',import.meta.url)));if(!release.endsWith('/releases/ci-'+source))throw Error('Run only the exact immutable reviewed release helper');
 process.loadEnvFile('/home/dunerealms/.config/dunerealms.env');const e=process.env;
 const c=await mysql.createConnection({host:e.DB_HOST||'127.0.0.1',port:Number(e.DB_PORT||3306),user:e.DB_USER,password:e.DB_PASSWORD,database:e.DB_NAME,multipleStatements:false});let inTransaction=false;
 const db={companyDeedsEnabled:true,clanDeedsEnabled:true,organisationAccessEnabled:e.ORGANISATION_ACCESS_ENABLED==='true',
  query:async(sql,v=[])=> (await c.execute(sql,v))[0],
  prepare(sql){let values=[];return {bind(...v){values=v;return this;},async first(){return (await c.execute(sql,values))[0][0]||null;},async all(){return {results:(await c.execute(sql,values))[0]};},async run(connection=c){return {meta:{changes:(await connection.execute(sql,values))[0].affectedRows}};}};},
  async readSnapshot(work){if(inTransaction)return work(db);await c.query('START TRANSACTION READ ONLY');try{const result=await work(db);await c.commit();return result;}catch(error){await c.rollback();throw error;}},
  async batch(statements){if(inTransaction)throw Error('Nested membership transaction refused');await c.beginTransaction();inTransaction=true;try{const results=[];for(const s of statements)results.push(await s.run(c));await c.commit();return results;}catch(error){await c.rollback();throw error;}finally{inTransaction=false;}}
 };
 try{
  const plan=await ownerRosterPlan(db,targets),summary={source,requestId,clan:plan.clan.name,company:plan.company.name,targets:plan.targets.map(t=>({username:t.username,addClan:t.addClan,addCompany:t.addCompany})),role:'member',financialTransactions:false};
  if(!args.includes('--apply')){console.log(JSON.stringify({applied:false,...summary}));return;}
  const backup=resolve('/root/dunerealms-owner-roster-backups',requestId||'invalid');if(!/^[a-f0-9]{8}(?:-[a-f0-9]{4}){3}-[a-f0-9]{12}$/i.test(requestId||''))throw Error('Stable operation UUID required');
  await mkdir(backup,{recursive:true,mode:0o700});
  try{await writeFile(resolve(backup,'plan.before.json'),JSON.stringify(plan),{mode:0o600,flag:'wx'});}catch(error){if(error.code!=='EEXIST')throw error;const prior=JSON.parse(await readFile(resolve(backup,'plan.before.json'),'utf8'));if(prior.actor.id!==plan.actor.id||prior.clan.id!==plan.clan.id||prior.company.id!==plan.company.id||JSON.stringify(prior.targets.map(t=>[t.id,t.minecraftUuid]))!==JSON.stringify(plan.targets.map(t=>[t.id,t.minecraftUuid])))throw Error('Private operation backup belongs to different input');}
  const result=await applyOwnerRosterAdditions(db,plan,{requestId});
  await writeFile(resolve(backup,'result.json'),JSON.stringify({source,...result}),{mode:0o600});
  console.log(JSON.stringify({...summary,applied:result.applied,replayed:!!result.replayed,alreadyMembers:!!result.alreadyMembers,backup}));
 }finally{await c.end();}
}
if(process.argv[1]&&import.meta.url===pathToFileURL(await realpath(resolve(process.argv[1]))).href)await main();
