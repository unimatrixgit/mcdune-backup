import test from 'node:test';
import assert from 'node:assert/strict';
import {BUREAU_READS,dateText} from '../control-panel/public/cp-v2/cp-v2-bureau-data.mjs';
test('all Bureau adapters call explicit same-origin read contracts',()=>{
 const endpoints=new Set(['/api/companies/manage?view=registry','/api/companies/manage?view=events','/api/cp/posts','/api/cp/exchange','/api/kits/catalogue','/api/quests/admin','/api/servers','/api/bank/staff','/api/cp/forum/reports','/api/overview/staff']);
 for(const tabs of Object.values(BUREAU_READS)){assert.equal(tabs.length,3);for(const tab of tabs){if(!tab.endpoint){assert.ok(tab.pending);continue;}assert.ok(endpoints.has(tab.endpoint));assert.doesNotMatch(tab.endpoint,/git|rewards|action|redeem|claim|tickets\?/);assert.ok(tab.columns.length>0);assert.equal(typeof tab.project,'function');assert.throws(()=>tab.project({}));}}
});
test('audit projections distinguish changes and never reveal raw details',()=>{
 const data={events:[{company:'Alpha',action:'register',actor:'Staff',created_at:1000,details_json:'private'},{company:'Alpha',action:'appoint-ceo',actor:'Staff',created_at:2000}]};
 assert.equal(BUREAU_READS['company-audit'][0].project(data).length,2);const changes=BUREAU_READS['company-audit'][1].project(data);assert.equal(changes.length,1);assert.equal(changes[0][1],'CEO appointment');assert.doesNotMatch(JSON.stringify(changes),/private/);
});
test('news views separate drafts from published records',()=>{
 const data={posts:[{title:'Draft',category:'updates',status:'draft'},{title:'Published',category:'updates',status:'published'}]};assert.equal(BUREAU_READS['website-posts'][0].project(data)[0][0],'Draft');assert.equal(BUREAU_READS['website-posts'][2].project(data)[0][0],'Published');
});
test('exchange outage is not mistaken for an empty register',()=>{assert.throws(()=>BUREAU_READS['exchange-admin'][0].project({connected:false,listings:[]}),/temporarily unavailable/);assert.deepEqual(BUREAU_READS['exchange-admin'][0].project({connected:true,listings:[]}),[]);});
test('kit prices preserve integer cents and reject invalid money',()=>{
 const project=BUREAU_READS['server-kits'][0].project;assert.equal(project({currency:'dunemarks',listings:[{name:'Test kit',sellerName:'Seller',quality:'common',priceCents:1}]})[0][3],'0.01');assert.throws(()=>project({currency:'dunemarks',listings:[{priceCents:1.5}]}));assert.throws(()=>project({currency:'unknown',listings:[]}));
});
test('dates are explicit UTC and missing records remain honest',()=>{assert.equal(dateText(0),'1970-01-01 00:00:00 UTC');assert.equal(dateText(null),'Not recorded');assert.equal(dateText('invalid'),'Not recorded');assert.equal(BUREAU_READS['company-management-v2'][1].project({companies:[{name:'Alpha',founder:null,ceo:null}]})[0][2],'Not appointed');});
test('read-only treasury preserves decimal strings',()=>{assert.deepEqual(BUREAU_READS['staff-bank'][0].project({bank:{currency:'dunemarks',balanceDunemarks:'123456789012345678.99',accountNumber:'Account'}}),[['Imperial Revenue','123456789012345678.99','Account']]);});
