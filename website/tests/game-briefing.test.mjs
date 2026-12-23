import test from 'node:test';import assert from 'node:assert/strict';
import {createGameBriefing,readGameMemberships} from '../node/game-briefing.mjs';
import {LocalD1} from './d1-adapter.mjs';
import {currentMentorPolicy,POL_MENTOR_POLICY} from '../node/pol-mentor-rewards.mjs';
import {STAFF_OFFICE_ACCOUNT_ID} from '../node/organisation-keys.mjs';
test('production query-only database can read the existing Reputation mentor policy without a transaction facade',async()=>{
 const policy=await currentMentorPolicy({async query(sql,args){assert.match(sql,/^SELECT /);assert.deepEqual(args,['policy:POL:S01:v3']);return [{key_id:'policy',details_json:JSON.stringify(POL_MENTOR_POLICY),used_at:100,revoked_at:null,key_type:'progression-policy',account_id:STAFF_OFFICE_ACCOUNT_ID,scope_id:args[0]}];}});assert.equal(policy.xpBonusBps,1000);
});
test('membership display excludes purchased children and passive offices without replacing the existing roster',async()=>{
 const db=new LocalD1("CREATE TABLE site_clans(id TEXT,name TEXT,active INT);CREATE TABLE site_clan_members(clan_id TEXT,user_id TEXT);CREATE TABLE corrino_companies(id TEXT,name TEXT,status TEXT,ceo_account_id TEXT);CREATE TABLE site_company_members(company_id TEXT,user_id TEXT);INSERT INTO site_clans VALUES('our','Our clan',1),('bought','Purchased child',1);INSERT INTO site_clan_members VALUES('our','one'),('bought','other');INSERT INTO corrino_companies VALUES('our','Our company','active','one'),('bought','Purchased subsidiary','active','other'),('pol','Passive order','active','memorial');");
 try{const rows=await readGameMemberships({query:async(sql,args)=>(await db.prepare(sql).bind(...args).all()).results},{id:'one'});assert.deepEqual(rows,{clans:['Our clan'],companies:['Our company']});}finally{db.close();}
});
const journal={state:'active',profile:{level:2,totalXP:80,effectiveXP:50,reserveXP:30},season:{id:'S01',curveBase:25,levelCap:70},quests:[{title:'Real active quest',keyId:'q',state:'active',progress:3,target:5,canClaim:false}]};
test('HUD reuses authoritative XP curves and limits bank balance to the current personal authority; reads are cached per actor',async()=>{
 let queries=0,reads=0;const bank={async query(sql,args){queries++;assert.match(sql,/^SELECT /);assert.deepEqual(args,['personal-one','one']);return [{id:1,balance_minor:'12345',reserved_minor:'100'},{id:2,balance_minor:'99999999',reserved_minor:'0'}];}};
 const personal={quests:{async list(){reads++;return journal;}}};const authority=async()=>({entities:[{id:'personal-one',kind:'person',key:'one',canView:true,accountRights:{1:{canView:true}}},{kind:'clan',name:'Our clan',canView:true},{kind:'company',name:'Private company',canView:false}]});
 const read=createGameBriefing({personal,pol:personal,bank,authority});const data=await read({id:'one'});assert.equal(data.personal.nextXP,75);assert.equal(data.reputation.xp,50);assert.equal(data.personal.quest,'Real active quest');assert.equal(data.bank.balance,'123.45');assert.equal(data.bank.available,'122.45');assert.deepEqual(data.clans,['Our clan']);assert.deepEqual(data.companies,[]);await read({id:'one'});assert.equal(queries,1);assert.equal(reads,2);
});
test('missing data stays unavailable, and another player cannot receive a cached personal report',async()=>{
 const read=createGameBriefing({personal:{quests:{async list(actor){if(actor.id==='two')throw Error('Unavailable');return journal;}}},pol:{quests:{async list(){throw Error('Unavailable');}}},authority:async()=>({entities:[]})});
 const one=await read({id:'one'}),two=await read({id:'two'});assert.equal(one.personal.level,2);assert.equal(two.personal,null);assert.equal(two.reputation,null);assert.equal(two.bank,null);
});
