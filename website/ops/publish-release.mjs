import {readFile,writeFile,mkdir,realpath} from 'node:fs/promises';
import {fileURLToPath,pathToFileURL} from 'node:url';
import {resolve} from 'node:path';
import mysql from 'mysql2/promise';
import {createMenuBadges} from '../node/menu-badges.mjs';
import {OFFICIAL_ACCOUNT} from '../node/official-account.mjs';

// This invokes the original release publisher with the existing verified Owner.
// Editorial rights alone are deliberately insufficient for this operator tool.
export async function releasePublication(db,user,version,{apply=false,revision}={}){
 const origin='https://cp.dunerealms.com',url=origin+'/api/staff/menu-badges';
 if(user?.id!==OFFICIAL_ACCOUNT.ownerId||user?.username!=='unimatrix999')throw Error('Existing verified Owner account required');
 const route=createMenuBadges(db,{CP_ORIGIN:origin},{authenticate:async()=>user,allowed:async()=>false});
 const response=await route(new Request(url));
 if(response.status!==200)throw Error('Existing release authority required');
 const before=await response.json();if(before.canManageRelease!==true)throw Error('Existing release authority required');
 if(!apply||before.releaseVersion===version)return {applied:false,before:before.releaseVersion,after:version,revision:before.revision};
 const result=await route(new Request(url,{method:'PUT',headers:{origin,'Content-Type':'application/json'},body:JSON.stringify({scope:'release',releaseVersion:version,revision:revision??before.revision})}));
 if(result.status!==200)throw Error('Original release publisher rejected update: '+result.status);
 const after=await result.json();return {applied:true,before:before.releaseVersion,after:after.releaseVersion,revision:after.revision};
}
async function main(){
 const args=process.argv.slice(2),source=args.find(a=>a.startsWith('--source='))?.slice(9);
 if(!/^[a-f0-9]{40}$/.test(source||'')||args.some(a=>a!=='--apply'&&!a.startsWith('--source=')))throw Error('Exact reviewed --source commit required');
 const release=await realpath(fileURLToPath(new URL('..',import.meta.url)));
 if(!release.endsWith('/releases/ci-'+source))throw Error('Run only the exact immutable reviewed release helper');
 const manifest=JSON.parse(await readFile(resolve(release,'web/release.json'),'utf8'));
 if(manifest.stage!=='beta'||manifest.version!=='1.0.4.0'||manifest.scope!=='Cooking & Baking Beta')throw Error('Reviewed Cooking & Baking release metadata required');
 process.loadEnvFile('/home/dunerealms/.config/dunerealms.env');const e=process.env;
 const c=await mysql.createConnection({host:e.DB_HOST||'127.0.0.1',port:Number(e.DB_PORT||3306),user:e.DB_USER,password:e.DB_PASSWORD,database:e.DB_NAME,multipleStatements:false});
 const db={query:async(sql,v=[])=> (await c.execute(sql,v))[0],prepare(sql){let values=[];return {bind(...v){values=v;return this;},async first(){return (await c.execute(sql,values))[0][0]||null;},async run(){return {meta:{changes:(await c.execute(sql,values))[0].affectedRows}};}};}};
 try{
  const user=await db.prepare("SELECT id,username FROM site_accounts WHERE id=? AND username='unimatrix999' AND password_hash NOT LIKE '!%'").bind(OFFICIAL_ACCOUNT.ownerId).first();
  const plan=await releasePublication(db,user,manifest.version);
  if(!args.includes('--apply')||plan.before===plan.after){console.log(JSON.stringify({source,...plan,financialTransactions:false}));return;}
  const backup=resolve('/root/dunerealms-release-publication-backups',new Date().toISOString().replace(/[:.]/g,'-'));await mkdir(backup,{recursive:true,mode:0o700});
  const row=await db.prepare('SELECT setting_value,updated_at FROM website_settings WHERE setting_key=?').bind('main_menu_badges').first();
  await writeFile(resolve(backup,'setting.before.json'),JSON.stringify(row),{mode:0o600,flag:'wx'});
  await c.beginTransaction();
  try{const result=await releasePublication(db,user,manifest.version,{apply:true,revision:plan.revision});await c.commit();console.log(JSON.stringify({source,...result,backup,financialTransactions:false}));}catch(error){await c.rollback();throw error;}
 }finally{await c.end();}
}
if(process.argv[1]&&import.meta.url===pathToFileURL(await realpath(resolve(process.argv[1]))).href)await main();
