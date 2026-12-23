import test from 'node:test';import assert from 'node:assert/strict';import {LocalD1} from './d1-adapter.mjs';import {readPoliticalIdentity} from '../node/political-identity.mjs';
test('register honours cannot recreate an expired political deed',async()=>{
 const db=new LocalD1(`CREATE TABLE site_accounts(id TEXT,username TEXT,display_name TEXT,password_hash TEXT);CREATE TABLE political_office_terms(id TEXT,kind TEXT,faction TEXT,office TEXT,starts_at INT,expires_at INT,outcome TEXT,user_id TEXT,player_uuid TEXT,streak INT);CREATE TABLE political_election_honours(player_uuid TEXT,kind TEXT,faction TEXT,term_id TEXT,earned_at INT);`);
 try{db.sqlite.exec(`INSERT INTO site_accounts VALUES('u','Citizen','Citizen','hash');INSERT INTO political_office_terms VALUES('old','imperial','imperium','emperor',1,50,'winner','u','mc',3);INSERT INTO political_election_honours VALUES('mc','imperial','imperium','old',1);`);
 const old=await readPoliticalIdentity(db,{id:'u',username:'Citizen'},{clock:()=>100});assert.equal(old.poldeeds.records.length,0);assert.equal(old.register.recognitions[0].title,'Ter Electus');
 db.sqlite.exec(`INSERT INTO political_office_terms VALUES('new','imperial','imperium','emperor',90,200,'winner','u','mc',4);`);
 const active=await readPoliticalIdentity(db,{id:'u',username:'Citizen'},{clock:()=>100});assert.equal(active.poldeeds.records[0].office,'emperor');assert.equal(active.register.recognitions.length,1);
 db.sqlite.exec(`UPDATE political_election_honours SET faction='atreides'`);assert.equal((await readPoliticalIdentity(db,{id:'u',username:'Citizen'},{clock:()=>100})).register.recognitions.length,0);
 }finally{db.close();}
});
