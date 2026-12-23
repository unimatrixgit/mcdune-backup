import test from 'node:test';import assert from 'node:assert/strict';
import {DatabaseSync} from 'node:sqlite';import {randomUUID,createHash} from 'node:crypto';
import {createUpgradeTokens} from '../control-panel/upgrade-tokens.mjs';
import {defaultKitEquipment} from '../control-panel/public/kit-design-model.mjs';
import {kitEquipmentRegister} from '../control-panel/kit-equipment-store.mjs';

function fixture({auditFailure=false}={}){
 const sql=new DatabaseSync(':memory:'),user={id:randomUUID()},player=randomUUID(),kitId=randomUUID(),code='DRU-'+'A'.repeat(48);
 sql.exec(`CREATE TABLE site_game_links(user_id TEXT,minecraft_uuid TEXT);
 CREATE TABLE site_upgrade_tokens(id TEXT,code_hash TEXT,owner_user_id TEXT,minecraft_uuid TEXT,used_at INTEGER,blueprint_id TEXT,result_json TEXT);
 CREATE TABLE site_kit_blueprints(id TEXT,owner_user_id TEXT,quality TEXT,commerce_kind TEXT,version INTEGER,active INTEGER,upgrade_json TEXT,updated_at INTEGER);
 CREATE TABLE site_kit_equipment(kit_id TEXT,blueprint_version INTEGER,equipment_json TEXT);
 CREATE TABLE site_kit_listings(id TEXT,blueprint_id TEXT,published INTEGER,version INTEGER,updated_at INTEGER);
 CREATE TABLE account_audit(id TEXT,actor_id TEXT,action TEXT ${auditFailure?"CHECK(action!='legendary-upgrade-roll')":''},details TEXT,created_at INTEGER);`);
 const equipment=defaultKitEquipment();equipment.banner.enabled=true;equipment.banner.name='Scarlet Standard';equipment.armor.helmet.trim.pattern='silence';
 sql.prepare('INSERT INTO site_game_links VALUES(?,?)').run(user.id,player);
 sql.prepare('INSERT INTO site_upgrade_tokens VALUES(?,?,?,?,NULL,NULL,NULL)').run(randomUUID(),createHash('sha256').update(code).digest('hex'),user.id,player);
 sql.prepare("INSERT INTO site_kit_blueprints VALUES(?,?,'legendary','personal_sale',1,1,NULL,0)").run(kitId,user.id);
 sql.prepare('INSERT INTO site_kit_equipment VALUES(?,1,?)').run(kitId,JSON.stringify(equipment));
 sql.prepare('INSERT INTO site_kit_listings VALUES(?,?,1,1,0)').run(randomUUID(),kitId);
 const execute=async(text,values=[])=>{const statement=sql.prepare(text.replace(/ FOR (?:SHARE|UPDATE)/g,''));return /^SELECT/.test(text)?[statement.all(...values)]:[{affectedRows:statement.run(...values).changes}];};
 const db={prepare(text){let values=[];return {bind(...args){values=args;return this;},async first(){return (await execute(text,values))[0][0]||null;},async all(){return {results:(await execute(text,values))[0]};}};},async batch(operations){sql.exec('BEGIN');try{const results=[];for(const operation of operations)results.push(await operation.run({execute}));sql.exec('COMMIT');return results;}catch(error){sql.exec('ROLLBACK');throw error;}}};
 const handler=createUpgradeTokens(db,{}, {authenticate:async()=>user,access:async()=>({nodes:['web.menu.inventory']}),randomInt:()=>1});
 const request=()=>new Request('https://cp.dunerealms.com/api/kits/upgrade-tokens',{method:'POST',headers:{Origin:'https://cp.dunerealms.com','Content-Type':'application/json'},body:JSON.stringify({action:'roll',code,blueprintId:kitId,version:1})});
 return {sql,db,handler,request,kitId,equipment};
}

test('a Legendary reroll preserves custom trims, banner and lore across its new revision and replay',async()=>{
 const f=fixture();try{
  assert.equal((await f.handler(f.request())).status,200);
  const stored=await kitEquipmentRegister(f.db,[{id:f.kitId,version:2}]);assert.deepEqual(stored.get(f.kitId),f.equipment);
  const replay=await f.handler(f.request());assert.equal(replay.status,200);assert.equal((await replay.json()).replayed,true);
  assert.equal(f.sql.prepare('SELECT blueprint_version FROM site_kit_equipment').get().blueprint_version,2);
  assert.equal(f.sql.prepare('SELECT COUNT(*) n FROM account_audit').get().n,1);
 }finally{f.sql.close();}
});

test('failed upgrade audit rolls equipment revision and token consumption back with the design',async()=>{
 const f=fixture({auditFailure:true});try{
  await assert.rejects(f.handler(f.request()));
  assert.equal(f.sql.prepare('SELECT version FROM site_kit_blueprints').get().version,1);
  assert.equal(f.sql.prepare('SELECT blueprint_version FROM site_kit_equipment').get().blueprint_version,1);
  assert.equal(f.sql.prepare('SELECT used_at FROM site_upgrade_tokens').get().used_at,null);
  assert.equal(f.sql.prepare('SELECT published FROM site_kit_listings').get().published,1);
 }finally{f.sql.close();}
});
