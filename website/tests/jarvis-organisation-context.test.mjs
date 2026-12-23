import test from 'node:test';
import assert from 'node:assert/strict';
import {randomUUID} from 'node:crypto';
import {jarvisRequestFixture} from './jarvis-request-fixture.mjs';
import {createJarvisServices} from '../node/jarvis-api.mjs';

async function setup(){
 const f=await jarvisRequestFixture(),companyId=randomUUID();let actor=f.people.Owner,now=50;
 f.db.sqlite.exec('CREATE TABLE corrino_companies(id TEXT,slug TEXT,name TEXT,founded_by TEXT,ceo_account_id TEXT,status TEXT);CREATE TABLE political_office_terms(id TEXT,user_id TEXT,kind TEXT,faction TEXT,office TEXT,outcome TEXT,starts_at INT,expires_at INT);');
 f.db.sqlite.prepare("INSERT INTO corrino_companies VALUES(?,'commercial','Commercial Enterprise',?,?,'active')").run(companyId,f.people.Owner.id,f.people.Alpha.id);
 f.db.sqlite.prepare("INSERT INTO political_office_terms VALUES(?,?,'house','atreides','house_leader','winner',10,100)").run(randomUUID(),f.people.Owner.id);
 const {api}=createJarvisServices(f.db,f.bank,{POSTBANK_ENABLED:'true'},{authenticate:async()=>actor,access:async()=>({nodes:['web.menu.game']}),clock:()=>now,edition:async()=>({stage:'alpha',version:'1.0.1.1',season:'S01'})});
 return {...f,companyId,actor:name=>actor=f.people[name]||null,time:value=>now=value,call:(path,body)=>api(new Request('https://cp.dunerealms.com/api/jarvis/'+path,body?{method:'POST',headers:{origin:'https://cp.dunerealms.com','Content-Type':'application/json'},body:JSON.stringify(body)}:{}))};
}

test('Company Exchange context follows its own current register without borrowing a clan quota or charging',async()=>{
 const f=await setup();try{
  let r=await f.call('context?kind=company&id='+f.companyId);assert.equal(r.status,200);const data=await r.json();assert.equal(data.name,'Commercial Enterprise');assert.equal(data.canView,true);assert.equal(data.canPublish,false);assert.equal(data.recruitment,null);assert.equal(data.charterKind,null);assert.deepEqual(data.applications,[]);assert.deepEqual(data.accounts,[]);assert.match(data.links.profile,/companies\/commercial$/);
  const before=(await f.bank.first('SELECT COUNT(*) n FROM jarvis_listings')).n;
  r=await f.call('publish',{kind:'company',organisationId:f.companyId,requestId:randomUUID(),title:'Forged clan quota',message:'',expectedPriceMinor:0,confirmed:true});assert.equal(r.status,403);assert.equal((await f.bank.first('SELECT COUNT(*) n FROM jarvis_listings')).n,before);assert.equal((await f.bank.first('SELECT COUNT(*) n FROM pb_orders')).n,0);
  f.actor('Alpha');assert.equal((await f.call('context?kind=company&id='+f.companyId)).status,200);f.actor('Beta');assert.equal((await f.call('context?kind=company&id='+f.companyId)).status,403);f.actor('Owner');assert.equal((await f.call('context?kind=company&id='+f.clanId)).status,403);
  f.db.sqlite.prepare("UPDATE corrino_companies SET status='archived' WHERE id=?").run(f.companyId);assert.equal((await f.call('context?kind=company&id='+f.companyId)).status,403);
 }finally{f.close();}
});

test('Political House context requires exactly one current matching office deed and cannot create free membership',async()=>{
 const f=await setup();try{
  let r=await f.call('context?kind=politics&id=atreides');assert.equal(r.status,200);const data=await r.json();assert.equal(data.membershipSource,'active-office-deed');assert.equal(data.officeDeed.expiresAt,100);assert.equal(data.canPublish,false);assert.equal(data.canReview,false);assert.equal(data.recruitment,null);assert.match(data.links.elections,/#household\/campaigns$/);
  assert.equal((await f.call('publish',{kind:'politics',organisationId:'atreides',requestId:randomUUID(),title:'Appoint someone',message:'',expectedPriceMinor:0,confirmed:true})).status,403);
  f.actor('Alpha');assert.equal((await f.call('context?kind=politics&id=atreides')).status,403);f.actor('Owner');f.time(100);assert.equal((await f.call('context?kind=politics&id=atreides')).status,403);f.time(50);
  f.db.sqlite.prepare("INSERT INTO political_office_terms VALUES(?,?,'house','atreides','house_leader','winner',10,100)").run(randomUUID(),f.people.Owner.id);assert.equal((await f.call('context?kind=politics&id=atreides')).status,403);
  assert.equal((await f.call('context?kind=politics&id=unknown')).status,404);f.actor(null);assert.equal((await f.call('context?kind=politics&id=atreides')).status,401);
 }finally{f.close();}
});
