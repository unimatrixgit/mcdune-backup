import {readFile,mkdir,writeFile} from 'node:fs/promises';
import {resolve} from 'node:path';
import {createHash} from 'node:crypto';
import mysql from 'mysql2/promise';
import {mysqlSql} from '../node/mysql.mjs';
import {can} from '../node/permissions.mjs';
import {createCMSItemPublications} from '../node/cms-item-publication.mjs';

// Explicit repair of an already published signed HQ listing. No schema
// initializer, key generation, inventory issuance or financial executor runs.
process.loadEnvFile('/home/dunerealms/.config/dunerealms.env');
const e=process.env,args=process.argv.slice(2),arg=name=>args[args.indexOf(name)+1];
const keyId=arg('--key'),listingId=arg('--listing'),username=arg('--actor'),apply=args.includes('--apply');
if(!/^[a-f0-9-]{36}$/i.test(keyId||'')||! /^[1-9]\d{0,17}$/.test(listingId||'')||! /^[A-Za-z0-9_]{1,32}$/.test(username||''))throw TypeError('Explicit --key, --listing and --actor required');
const game=new URL(e.DUNE_INVENTORY_DATABASE_URL).pathname.slice(1);if(!/^[a-z][a-z0-9_]{2,63}$/.test(game))throw TypeError('Verified game schema required');
const pool=mysql.createPool({host:e.DB_HOST||'127.0.0.1',port:Number(e.DB_PORT||3306),user:e.DB_USER,password:e.DB_PASSWORD,database:e.DB_NAME,connectionLimit:4,supportBigNumbers:true}),api=c=>{
 const store={async query(sql,values=[]){if(!apply&&!/^\s*SELECT\b/i.test(sql))throw Error('Plan is read-only');return(await c.execute(mysqlSql(sql),values))[0]},async first(sql,values=[]){return(await store.query(sql,values))[0]||null},prepare(sql){let values=[];return{bind(...args){values=args;return this},first:()=>store.first(sql,values),all:async()=>({results:await store.query(sql,values)})}}};return store;
};
const db={...api(pool),organisationAccessEnabled:e.ORGANISATION_ACCESS_ENABLED==='true',async transaction(work){const c=await pool.getConnection();try{await c.beginTransaction();const result=await work(api(c));await c.commit();return result;}catch(error){await c.rollback();throw error;}finally{c.release()}},async readSnapshot(work){const c=await pool.getConnection();try{await c.query('START TRANSACTION WITH CONSISTENT SNAPSHOT, READ ONLY');const result=await work({...db,...api(c)});await c.commit();return result;}catch(error){await c.rollback();throw error;}finally{c.release()}}};
const bankPool=mysql.createPool(JSON.parse(await readFile(e.POSTBANK_DB_CONFIG,'utf8'))),bank=api(bankPool);
try{
 const info='SELECT @@hostname host,@@port port,@@server_id server_id';const [centralInfo,bankInfo]=await Promise.all([db.first(info),bank.first(info)]);if(['host','port','server_id'].some(k=>String(centralInfo[k])!==String(bankInfo[k])))throw Error('Publication and bank must share the transaction server');
 const actor=await db.first("SELECT id,username,role FROM site_accounts WHERE LOWER(username)=LOWER(?) AND password_hash NOT LIKE '!%'",[username]);
 const authorize=async a=>!!a&&await can(db,a,'web.items.manage')&&await can(db,a,'dune.items.give');if(!await authorize(actor))throw Error('Current staff publication authority required');
 const publications=createCMSItemPublications(db,null,{secret:e.GAME_LINK_SECRET,gameSchema:game,bank,authorize});
 const candidate=(await publications.candidates(actor)).find(p=>p.keyId===keyId&&p.listingId===listingId);if(!candidate)throw Error('Exact signed official publication not found');
 if(!apply){console.log(JSON.stringify({applied:false,...candidate,financialWrites:false}));}
 else{
  const row=await db.first('SELECT id,seller,origin,category,material,quantity,price,payload FROM `'+game+'`.dune_exchange_listings WHERE id=?',[listingId]);const {payload,...metadata}=row;
  const backup=resolve('/root/dunerealms-cms-publication-backups',new Date().toISOString().replace(/[:.]/g,'-'));await mkdir(backup,{recursive:true,mode:0o700});
  const prior=await db.first('SELECT * FROM jarvis_item_publications WHERE key_id=?',[keyId]);await writeFile(resolve(backup,'before.json'),JSON.stringify({keyId,listing:metadata,payloadHash:createHash('sha256').update(payload).digest('hex'),publication:prior},null,2),{mode:0o600,flag:'wx'});
  const result=await publications.seal(actor,{keyId,listingId});console.log(JSON.stringify({applied:true,...result,backup,financialWrites:false}));
 }
}finally{await pool.end();await bankPool.end()}
