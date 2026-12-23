import test from 'node:test';import assert from 'node:assert/strict';import {randomUUID} from 'node:crypto';
import {companyFixture} from './company-deed-fixture.mjs';import {initializeProgression} from '../node/progression-schema.mjs';import {createXPInstruments} from '../node/progression-xp-instruments.mjs';
async function fixture(){const f=await companyFixture();await initializeProgression(f.db);
 await f.db.query("INSERT INTO jarvis_progression_seasons(season_id,starts_at,ends_at,level_cap,curve_base,state) VALUES('S01',0,1000,3,25,'closed'),('S02',1000,5000,4,25,'active')");
 const cases=new Map([['BAN-42',{accountId:f.people.Member.id,approved:true,maxXP:200}]]);let staff=true;
 const service=createXPInstruments(f.db,f.keys,{clock:()=>2000,authorizeIssue:async actor=>staff&&actor.id===f.people.Owner.id,resolveCase:async(tx,id)=>cases.get(id)});
 return {...f,cases,service,revokeStaff:()=>{staff=false;},async balance(){return f.db.first('SELECT * FROM jarvis_progression_accounts WHERE account_id=?',[f.people.Member.id]);}};
}
test('ticket-backed XP correction reserves its approved budget and redeems once into capped balance',async()=>{
 const f=await fixture();try{
 const request={accountId:f.people.Member.id,caseReference:'BAN-42',amountXP:200,requestId:randomUUID()};
 const key=await f.service.issueCorrection(f.people.Owner,request);assert.equal((await f.service.issueCorrection(f.people.Owner,request)).created,false);
 await assert.rejects(f.service.issueCorrection(f.people.Owner,{...request,amountXP:1,requestId:randomUUID()}),/uncompensated/);
 const claim={code:key.code,keyType:'xp-correction',requestId:randomUUID()};
 await assert.rejects(f.service.redeem(f.people.Other,claim),/unavailable/);
 await f.service.redeem(f.people.Member,claim);assert.equal((await f.service.redeem(f.people.Member,claim)).replayed,true);
 const balance=await f.balance();assert.equal(balance.total_xp,200);assert.equal(balance.effective_xp,150);assert.equal(balance.level_no,4);
 assert.equal((await f.db.query('SELECT id FROM jarvis_progression_history')).length,1);
 }finally{f.db.close();}
});
test('revoked case approval or staff authority cannot issue or consume XP',async()=>{
 const f=await fixture();try{
 const input={accountId:f.people.Member.id,caseReference:'BAN-42',amountXP:100,requestId:randomUUID()},key=await f.service.issueCorrection(f.people.Owner,input);
 f.cases.get('BAN-42').approved=false;
 await assert.rejects(f.service.redeem(f.people.Member,{code:key.code,keyType:'xp-correction',requestId:randomUUID()}),/approved/);
 assert.equal((await f.balance()).total_xp,0);assert.equal((await f.keys.list(f.people.Member.id))[0].status,'available');
 f.revokeStaff();await assert.rejects(f.service.issueCorrection(f.people.Owner,{...input,requestId:randomUUID()}),/permission/);
 }finally{f.db.close();}
});
test('sealed season transfer releases existing reserve once and never credits lifetime XP twice',async()=>{
 const f=await fixture();try{
 await f.db.query('INSERT INTO jarvis_progression_accounts(account_id,total_xp,effective_xp,level_no,version,updated_at) VALUES(?,200,75,3,1,0)',[f.people.Member.id]);
 const key=await f.service.issueTransfer(f.people.Owner,{accountId:f.people.Member.id,fromSeason:'S01',toSeason:'S02'}),claim={code:key.code,keyType:'xp-transfer',requestId:randomUUID()};
 await f.service.redeem(f.people.Member,claim);assert.equal((await f.service.redeem(f.people.Member,claim)).replayed,true);
 const balance=await f.balance();assert.equal(balance.total_xp,200);assert.equal(balance.effective_xp,150);
 assert.equal((await f.service.issueTransfer(f.people.Owner,{accountId:f.people.Member.id,fromSeason:'S01',toSeason:'S02'})).created,false);
 await assert.rejects(f.service.issueTransfer(f.people.Owner,{accountId:f.people.Member.id,fromSeason:'S02',toSeason:'S01'}),/sealed/);
 }finally{f.db.close();}
});
