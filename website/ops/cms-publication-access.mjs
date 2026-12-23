import {readFile,writeFile,mkdir} from 'node:fs/promises';
import {execFileSync} from 'node:child_process';
import {pathToFileURL} from 'node:url';
import {resolve} from 'node:path';
import mysql from 'mysql2/promise';

export function publicationAccessPlan({centralSchema,gameSchema,centralIdentity,bankIdentity}){
 const db=value=>{if(!/^[a-z][a-z0-9_]{2,63}$/.test(value||''))throw TypeError('Verified schema required');return '`'+value+'`';};
 const principal=value=>{const parts=String(value).split('@');if(parts.length!==2||parts.some(p=>! /^[a-zA-Z0-9_.%:-]+$/.test(p)))throw TypeError('Verified application identity required');return parts.map(p=>"'"+p+"'").join('@');};
 const central=db(centralSchema),game=db(gameSchema),site=principal(centralIdentity),bank=principal(bankIdentity);
 return [
  `GRANT SELECT,INSERT ON ${central}.jarvis_item_publications TO ${bank}`,
  ...['organisation_keys','jarvis_item_design_versions','site_accounts'].map(t=>`GRANT SELECT ON ${central}.${t} TO ${bank}`),
  `GRANT SELECT ON ${game}.dune_exchange_listings TO ${site}`,
  `GRANT UPDATE(category),DELETE ON ${game}.dune_exchange_listings TO ${site}`,
  `GRANT SELECT ON ${game}.dune_exchange_deliveries TO ${site}`,
  `GRANT INSERT(seller,seller_name,origin,category,material,quantity,price,payload,display_name) ON ${game}.dune_exchange_listings TO ${bank}`,
  `GRANT SELECT,INSERT(id,actor_uuid,kind,fingerprint,listing_id,created_at) ON ${game}.dune_exchange_inventory_ops TO ${bank}`
 ];
}
async function main(){
 process.loadEnvFile('/home/dunerealms/.config/dunerealms.env');const e=process.env,raw=JSON.parse(await readFile(e.POSTBANK_DB_CONFIG,'utf8'));
 const site=await mysql.createConnection({host:e.DB_HOST||'127.0.0.1',port:Number(e.DB_PORT||3306),user:e.DB_USER,password:e.DB_PASSWORD,database:e.DB_NAME}),bank=await mysql.createConnection(raw);
 try{
  const [a]=await site.query('SELECT CURRENT_USER() identity,DATABASE() name,@@hostname host,@@port port,@@server_id server_id'),[b]=await bank.query('SELECT CURRENT_USER() identity,@@hostname host,@@port port,@@server_id server_id');
  if(['host','port','server_id'].some(k=>String(a[0][k])!==String(b[0][k])))throw Error('Publication records must share the bank transaction server');
  const plan=publicationAccessPlan({centralSchema:a[0].name,gameSchema:new URL(e.DUNE_INVENTORY_DATABASE_URL).pathname.slice(1),centralIdentity:a[0].identity,bankIdentity:b[0].identity});
  if(!process.argv.includes('--apply')){console.log(JSON.stringify({applied:false,statements:plan},null,2));return;}
  const backup=resolve('/root/dunerealms-cms-access-backups',new Date().toISOString().replace(/[:.]/g,'-'));await mkdir(backup,{recursive:true,mode:0o700});
  // Root's existing local MySQL administration connection; no app password is
  // interpolated into a shell or an argument. Application secrets stay private.
  const identities=[a[0].identity,b[0].identity];for(let i=0;i<identities.length;i++){const user=identities[i].split('@').map(p=>"'"+p+"'").join('@');const grants=execFileSync('mysql',['--batch','--raw','--skip-column-names','--execute','SHOW GRANTS FOR '+user],{encoding:'utf8'});await writeFile(resolve(backup,'principal-'+i+'.sql'),grants,{mode:0o600,flag:'wx'});}
  for(const sql of plan)execFileSync('mysql',['--execute',sql],{stdio:['ignore','pipe','pipe']});
  console.log(JSON.stringify({applied:true,statements:plan.length,backup}));
 }finally{await site.end();await bank.end();}
}
if(process.argv[1]&&import.meta.url===pathToFileURL(resolve(process.argv[1])).href)await main();
