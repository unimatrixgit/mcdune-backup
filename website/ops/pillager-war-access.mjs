import {readFile,writeFile,mkdir,realpath} from 'node:fs/promises';
import {execFileSync} from 'node:child_process';
import {pathToFileURL,fileURLToPath} from 'node:url';
import {resolve} from 'node:path';
import mysql from 'mysql2/promise';

export const RAID_WAR_TABLES=Object.freeze(['jarvis_war_calendar_guard','jarvis_war_proposals','jarvis_war_slots','jarvis_war_rosters','jarvis_war_history','jarvis_war_campaigns','jarvis_war_roster_keys','jarvis_events','jarvis_event_history']);
export function raidWarAccessPlan({bankSchema,centralIdentity}){
 if(!/^[a-z][a-z0-9_]{2,63}$/.test(bankSchema||''))throw TypeError('Verified bank schema required');
 const parts=String(centralIdentity).split('@');
 if(parts.length!==2||parts.some(p=>! /^[a-zA-Z0-9_.%:-]+$/.test(p))||parts[0]==='root'||parts[0].startsWith('mysql.'))throw TypeError('Verified existing application identity required');
 const principal=parts.map(p=>"'"+p+"'").join('@');
 return RAID_WAR_TABLES.map(t=>`GRANT SELECT,INSERT,UPDATE ON \`${bankSchema}\`.\`${t}\` TO ${principal}`);
}
async function main(){
 const args=process.argv.slice(2),source=args.find(a=>a.startsWith('--source='))?.slice(9);
 if(!/^[a-f0-9]{40}$/.test(source||'')||args.some(a=>a!=='--apply'&&!a.startsWith('--source=')))throw Error('Exact reviewed --source commit required');
 const release=await realpath(fileURLToPath(new URL('..',import.meta.url)));
 if(!release.endsWith('/releases/ci-'+source))throw Error('Run only the exact immutable reviewed release helper');
 process.loadEnvFile('/home/dunerealms/.config/dunerealms.env');const e=process.env,raw=JSON.parse(await readFile(e.POSTBANK_DB_CONFIG,'utf8'));
 const site=await mysql.createConnection({host:e.DB_HOST||'127.0.0.1',port:Number(e.DB_PORT||3306),user:e.DB_USER,password:e.DB_PASSWORD,database:e.DB_NAME}),bank=await mysql.createConnection(raw);
 try{
  const [a]=await site.query('SELECT CURRENT_USER() identity,@@hostname host,@@port port,@@server_id server_id'),[b]=await bank.query('SELECT DATABASE() name,@@hostname host,@@port port,@@server_id server_id');
  if(a[0].identity.split('@')[0]!==e.DB_USER||['host','port','server_id'].some(k=>String(a[0][k])!==String(b[0][k])))throw Error('The original service identity and same transaction server are required');
  const plan=raidWarAccessPlan({bankSchema:b[0].name,centralIdentity:a[0].identity});
  const [tables]=await bank.execute('SELECT TABLE_NAME name,ENGINE engine FROM information_schema.TABLES WHERE TABLE_SCHEMA=? AND TABLE_NAME IN ('+RAID_WAR_TABLES.map(()=>'?').join(',')+')',[b[0].name,...RAID_WAR_TABLES]);
  if(RAID_WAR_TABLES.some(t=>!tables.some(r=>r.name===t&&String(r.engine).toLowerCase()==='innodb')))throw Error('Existing transactional war tables are required; this helper creates none');
  if(!args.includes('--apply')){console.log(JSON.stringify({applied:false,source,tables:RAID_WAR_TABLES,privileges:['SELECT','INSERT','UPDATE'],financialTransactions:false}));return;}
  const backup=resolve('/root/dunerealms-pillager-access-backups',new Date().toISOString().replace(/[:.]/g,'-'));await mkdir(backup,{recursive:true,mode:0o700});
  const principal=a[0].identity.split('@').map(p=>"'"+p+"'").join('@');
  const grants=execFileSync('mysql',['--batch','--raw','--skip-column-names','--execute','SHOW GRANTS FOR '+principal],{encoding:'utf8',stdio:['ignore','pipe','pipe']});
  await writeFile(resolve(backup,'grants.before.sql'),grants,{mode:0o600,flag:'wx'});await writeFile(resolve(backup,'plan.json'),JSON.stringify({source,statements:plan}),{mode:0o600,flag:'wx'});
  for(const sql of plan)execFileSync('mysql',['--execute',sql],{stdio:['ignore','pipe','pipe']});
  const after=execFileSync('mysql',['--batch','--raw','--skip-column-names','--execute','SHOW GRANTS FOR '+principal],{encoding:'utf8',stdio:['ignore','pipe','pipe']});await writeFile(resolve(backup,'grants.after.sql'),after,{mode:0o600,flag:'wx'});
  // Metadata checks and poll are read-only. A setup bug cannot execute a payment.
  const adapt=c=>({query:async(sql,v=[])=>{if(!/^\s*SELECT\b/i.test(sql))throw Error('Read-only readiness required');return(await c.execute(sql,v))[0];},first:async(sql,v=[])=>{if(!/^\s*SELECT\b/i.test(sql))throw Error('Read-only readiness required');return(await c.execute(sql,v))[0][0]||null;},transaction:async()=>{throw Error('No financial transaction allowed during setup');}});
  const {createImperialRaidRuntime}=await import('../node/imperial-raid-runtime.mjs');const result=await createImperialRaidRuntime(adapt(site),adapt(bank),null).execute({action:'poll',server:'arrakis'});
  if(result.ok!==true||result.schema!==1||!Array.isArray(result.orders))throw Error('Original atomic raid readiness failed; preserve the private grant backup');
  console.log(JSON.stringify({applied:true,source,tables:RAID_WAR_TABLES,privileges:['SELECT','INSERT','UPDATE'],backup,readOnlyReadiness:true,financialTransactions:false}));
 }finally{await site.end();await bank.end();}
}
if(process.argv[1]&&import.meta.url===pathToFileURL(await realpath(resolve(process.argv[1]))).href)await main();
