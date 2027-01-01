import {JARVIS_LISTING_SCHEMA} from '../node/jarvis-listings.mjs';
import test from 'node:test';import assert from 'node:assert/strict';import {randomUUID} from 'node:crypto';
import {BankFixture} from './postbank-fixture.mjs';
import {campaignQuote,createElectionCampaigns,CAMPAIGN_SCHEMA,CAMPAIGN_RATES,campaignDestination} from '../node/election-campaigns.mjs';
const start=Date.parse('2026-12-13T15:00:00Z'),now=start-6*86400000,actor={id:randomUUID()},application={id:randomUUID(),user_id:actor.id,public_id:'APP-IMP-2026-000001',kind:'imperial',faction:'imperium',election_start:start,status:'submitted',candidate_name:'Candidate'};
test('campaign cards and promotions link to the correct election candidate directory',()=>{for(const [kind,faction,target]of [['imperial','imperium','emperor'],['house','fremen','fremen'],['bene','veiled_concord','bene'],['guild','spacing_guild','guild'],['clan_delegate','clans','clan-delegate']])assert.equal(campaignDestination(kind,faction),'https://www.dunerealms.com/government.html#directory/candidates-'+target);});
test('every campaign tariff, featured uplift and seven-day whole-hour window follows the agreed policy',()=>{
 for(const [kind,rate]of Object.entries(CAMPAIGN_RATES)){const a={...application,kind,election_start:kind==='house'?Date.parse('2026-12-13T09:00:00Z'):start};for(const placement of ['standard','featured'])assert.equal(campaignQuote(a,{placement,hours:[a.election_start-3600000]},now).totalMinor,rate*(placement==='featured'?1.5:1));}
 for(const hours of [[start],[start-8*86400000],[now-3600000],[now+1],[now,now]])assert.throws(()=>campaignQuote(application,{placement:'featured',hours},now));
});
test('competing featured reservations serialize, charge once, and roll back the entire booking on a payment failure',async()=>{
 const bank=new BankFixture();try{for(const sql of [...CAMPAIGN_SCHEMA,...JARVIS_LISTING_SCHEMA])await bank.query(sql.replace(/ ENGINE=InnoDB DEFAULT CHARSET=utf8mb4/g,'').replace(/,INDEX \w+\([^)]*\)/g,'').replace(/UNIQUE KEY \w+\(/g,'UNIQUE('));bank.sqlite.exec('CREATE TABLE test_campaign_charges(id TEXT PRIMARY KEY,amount INT)');
 const central={prepare(){return {bind(id,user){return {async first(){return id===application.id&&user===actor.id?application:null;}};}};}};
 let fail=false;const service=createElectionCampaigns(central,bank,{clock:()=>now,edition:async()=>({stage:'alpha',version:'1.0.1.2',season:'S01'}),reserveFee:async(tx,input)=>{if(fail)throw Error('Insufficient funds');await tx.query('INSERT INTO test_campaign_charges VALUES(?,?)',[input.requestId,input.amountMinor]);}});
 const input={applicationId:application.id,requestId:randomUUID(),confirmed:true,title:'Candidate campaign',message:'A programme',hours:[now+3600000],placement:'featured',sourceAccount:'1',expectedTotalMinor:150000};
 const results=await Promise.allSettled([service.book(actor,input),service.book(actor,{...input,requestId:randomUUID()})]);assert.equal(results.filter(r=>r.status==='fulfilled').length,1);assert.equal((await bank.first('SELECT COUNT(*) n FROM test_campaign_charges')).n,1);
 const winner=results.find(r=>r.status==='fulfilled').value;assert.equal((await service.book(actor,input)).replayed,true);assert.equal((await bank.first('SELECT COUNT(*) n FROM jarvis_campaign_bookings')).n,1);
 await assert.rejects(()=>service.book(actor,{...input,title:'Changed message'}));fail=true;await assert.rejects(()=>service.book(actor,{...input,requestId:randomUUID(),hours:[now+7200000]}),/Insufficient/);assert.equal((await bank.first('SELECT COUNT(*) n FROM jarvis_campaign_hours')).n,1);
 const view=await service.context(actor,application.id);assert.equal(view.occupied.length,1);assert.equal(view.bookings[0].id,winner.id);
 assert.equal((await service.browse()).length,0,'scheduled campaigns are not public early');
 }finally{bank.close();}
});
