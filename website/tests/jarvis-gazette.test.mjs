import test from 'node:test';import assert from 'node:assert/strict';
import {GAZETTE_NAME,GAZETTE_EVENT_TYPES,gazetteEventEligible} from '../node/jarvis-gazette.mjs';import {newsWebhookPayload} from '../node/discord-news.mjs';
import {createGazettePublisher,GAZETTE_SCHEMA} from '../node/jarvis-gazette.mjs';
import {companyFixture} from './company-deed-fixture.mjs';
import {randomUUID} from 'node:crypto';
test('Gazette accepts confirmed public milestones, elections and war/peace only',()=>{
 for(const type of GAZETTE_EVENT_TYPES)assert(gazetteEventEligible({type,visibility:'public',confirmed:true,sourceId:'reference'}));
 assert(!gazetteEventEligible({type:'election-result',visibility:'private',confirmed:true,sourceId:'reference'}));
 assert(!gazetteEventEligible({type:'election-result',visibility:'public',confirmed:'true',sourceId:'reference'}));
 assert(!gazetteEventEligible({type:'private-support-case',visibility:'public',confirmed:true,sourceId:'reference'}));
});

test('confirmed Gazette facts reuse the editorial register and have one sealed, nonredeemable news instrument',async()=>{
 const f=await companyFixture();try{
  await f.db.query(GAZETTE_SCHEMA);await f.db.query('CREATE TABLE website_posts(id TEXT PRIMARY KEY,source_key TEXT UNIQUE,category TEXT,title TEXT,body TEXT,status TEXT,author_id TEXT,created_at INT,updated_at INT,published_at INT,version INT)');
  const actor={},event={type:'project-approved',sourceId:randomUUID(),visibility:'public',confirmed:true};let resolveCount=0;
  const service=createGazettePublisher(f.db,f.keys,{clock:()=>2000,authorize:async who=>who===actor,resolve:async()=>{resolveCount++;return{title:'A new server project',body:'A confirmed public project.',category:'news',occurredAt:1000};}});
  await assert.rejects(service.publish({},event),/authority/);assert.equal((await f.db.query('SELECT id FROM website_posts')).length,0);
  const first=await service.publish(actor,event),again=await service.publish(actor,event);
  assert.equal(first.created,true);assert.equal(again.created,false);assert.equal(first.postId,again.postId);assert.equal(resolveCount,1);assert.equal(first.code,undefined);
  assert.equal((await f.db.query('SELECT id FROM website_posts')).length,1);assert.equal((await f.db.query('SELECT id FROM jarvis_gazette_records')).length,1);
  await assert.rejects(f.keys.consume({keyType:'gazette-news'}),/sealed system records/i);
 }finally{f.db.close();}
});

test('unconfirmed or private facts cannot create news; invalid domain projections roll back their keys',async()=>{
 const f=await companyFixture();try{
  await f.db.query(GAZETTE_SCHEMA);const service=createGazettePublisher(f.db,f.keys,{authorize:async()=>true,resolve:async()=>null});
  await assert.rejects(service.publish({}, {type:'election-result',sourceId:'one',visibility:'private',confirmed:true}),/Confirmed public/);
  await assert.rejects(service.publish({}, {type:'election-result',sourceId:'one',visibility:'public',confirmed:true}),/confirmed public fact/);
  assert.equal((await f.db.query("SELECT id FROM organisation_keys WHERE key_type='gazette-news'")).length,0);
 }finally{f.db.close();}
});
test('Gazette branding retains human author attribution and blocks mentions',()=>{
 const payload=newsWebhookPayload({id:'test',title:'Confirmed project',body:'Public facts',category:'news',published_at:1,author_name:'Editor'});
 assert.equal(payload.username,GAZETTE_NAME);assert.match(payload.embeds[0].footer.text,/Editor/);assert.match(payload.embeds[0].footer.text,/Gazette/);assert.deepEqual(payload.allowed_mentions,{parse:[]});
});
