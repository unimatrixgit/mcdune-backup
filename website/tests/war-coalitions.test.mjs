import test from 'node:test';
import assert from 'node:assert/strict';
import {randomUUID} from 'node:crypto';
import {BankFixture} from './postbank-fixture.mjs';
import {WAR_EXCHANGE_SCHEMA} from '../node/war-exchange.mjs';
import {changeWarCoalition,readWarCoalitions} from '../node/war-coalitions.mjs';
test('coalitions require both current authorities, reset calendar consent and rosters, and safely replay',async()=>{
 const db=new BankFixture();try{
  for(const sql of WAR_EXCHANGE_SCHEMA)await db.query(sql.replace(' ENGINE=InnoDB DEFAULT CHARSET=utf8mb4',''));
  const side={kind:'politics',id:'atreides'},other={kind:'politics',id:'harkonnen'},ally={kind:'clan',id:randomUUID()},actors=[{id:randomUUID()},{id:randomUUID()}],id=randomUUID();let rights=true;
  const authorize=async(a,k,i)=>rights&&(a.id===actors[0].id&&k===side.kind&&i===side.id||a.id===actors[1].id&&k===ally.kind&&i===ally.id);
  await db.query("INSERT INTO jarvis_war_proposals VALUES(?,?,?,?,?,'world','War','Terms',?,'open',1,NULL,1,1)",[id,randomUUID(),actors[0].id,side.kind,side.id,JSON.stringify([side,other])]);
  await db.query('INSERT INTO jarvis_war_slots VALUES(?,?,?,?,?,?,?)',[id,'politics:atreides',3600000,7200000,actors[0].id,randomUUID(),1]);
  await db.query('INSERT INTO jarvis_war_rosters VALUES(?,?,?,?,?,?)',[id,'politics:atreides','[]',actors[0].id,randomUUID(),1]);
  const input={party:side,side,ally,accept:true,revision:1,requestId:randomUUID()},change=(actor,input)=>db.transaction(async tx=>changeWarCoalition(tx,{proposal:await tx.first('SELECT * FROM jarvis_war_proposals WHERE id=?',[id]),actor,input,authorize,choices:[side,other,ally],now:2}));
  assert.equal((await change(actors[0],input)).accepted,false);
  assert.equal((await db.first('SELECT COUNT(*) n FROM jarvis_war_slots')).n,0);assert.equal((await db.first('SELECT COUNT(*) n FROM jarvis_war_rosters')).n,0);
  assert.equal((await change(actors[0],input)).replayed,true);assert.equal((await db.first('SELECT revision FROM jarvis_war_proposals')).revision,2);
  await assert.rejects(change(actors[0],{...input,accept:false}),/reference conflict/);
  await assert.rejects(readWarCoalitions(db,id,{authorize,requireAgreement:true}),/both organisations/);
  const consent={...input,party:ally,revision:2,requestId:randomUUID()};assert.equal((await change(actors[1],consent)).accepted,true);assert.equal((await readWarCoalitions(db,id,{authorize,requireAgreement:true}))[0].accepted,true);
  rights=false;await assert.rejects(readWarCoalitions(db,id,{authorize,requireAgreement:true}),/both organisations/);
 }finally{db.close();}
});
