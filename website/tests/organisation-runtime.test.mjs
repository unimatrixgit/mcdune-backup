import test from 'node:test';import assert from 'node:assert/strict';
import {organisationRuntimeAccess} from '../node/organisation-runtime.mjs';
import {accessFor,DEFAULT_RANKS,NODES} from '../node/permissions.mjs';
const user={id:'11111111-1111-4111-8111-111111111111',role:'owners'};
const position={id:'job',scope_type:'branch',scope_key:'news_media',role_key:'officer',status:'active',starts_at:1,ends_at:null};
function database({assignments=[position],principal=null,service=null,nodes=['web.posts.edit']}={}){
 const db={organisationAccessEnabled:true,reads:0,
  async readSnapshot(fn){db.reads++;return fn({query:async sql=>{
   if(sql.includes('org_control_principals'))return principal?[{principal_kind:principal}]:[];
   if(sql.includes('site_account_policies'))return service?[service]:[];
   if(sql.includes('org_assignments'))return assignments;
   return [{scope_type:'branch',scope_key:'news_media',role_key:'officer',permissions_json:JSON.stringify(nodes),version:1}];
  }});},
  prepare(){return {bind(key){return {first:async()=>{
   const r=DEFAULT_RANKS.find(r=>r.key===key);
   return r?{rank_key:r.key,label:r.label,rank_level:r.level,kind:r.kind,permissions_json:JSON.stringify(r.nodes),version:1}:null;
  }};}};}
 };return db;
}
const resolve=(db,u=user,legacyRanks=[DEFAULT_RANKS.find(r=>r.key==='owners')])=>organisationRuntimeAccess(db,u,{registry:NODES,basicRank:DEFAULT_RANKS[0],legacyRanks,clock:()=>10});
test('Central activation removes legacy Owner bypass while preserving ordinary citizen access',async()=>{
 const result=await resolve(database());assert(result.nodes.includes('web.posts.edit'));assert(result.nodes.includes('web.bank.personal.view'));assert(!result.nodes.includes('web.bank.staff.manage'));assert(!result.nodes.includes('web.luckperms.edit'));assert.equal(result.rank,'org_officer');
});
test('Current legacy mode is unchanged; activated accessFor uses central assignments',async()=>{
 const db=database();db.organisationAccessEnabled=false;assert((await accessFor(db,user)).nodes.includes('web.bank.staff.manage'));assert.equal(db.reads,0);
 db.organisationAccessEnabled=true;assert(!(await accessFor(db,user)).nodes.includes('web.bank.staff.manage'));assert.equal(db.reads,1);
});
test('Revocation takes effect on the next request without cached grants',async()=>{
 const assignments=[{...position}],db=database({assignments});assert((await resolve(db)).nodes.includes('web.posts.edit'));assignments.length=0;const result=await resolve(db);assert(!result.nodes.includes('web.posts.edit'));assert.equal(result.rank,'user');assert.equal(db.reads,2);
});
test('Earned VIP and Order memberships survive while legacy staff grants disappear',async()=>{
 const ranks=[DEFAULT_RANKS.find(r=>r.key==='vip'),DEFAULT_RANKS.find(r=>r.key==='crysknife'),DEFAULT_RANKS.find(r=>r.key==='staff')];const result=await resolve(database({assignments:[]}),user,ranks);assert(result.ranks.includes('vip'));assert(result.ranks.includes('crysknife'));assert(!result.ranks.includes('staff'));assert(result.nodes.includes('duneess.chat.colors'));assert(!result.nodes.includes('web.tickets.staff'));
});
test('Only the pinned, exempt Dev identity retains its existing service access',async()=>{
 const db=database({principal:'service',service:{service_uuid:'00000000-0000-4000-8000-00000000de01',game_link_exempt:1}});
 assert.equal(await resolve(db,{...user,id:'f7b88778-f0bc-41cc-9227-d8ef2f52264d'}),null);await assert.rejects(resolve(db),/Invalid service/);
});
test('A malformed policy denies resolution instead of falling back to old privileged ranks',async()=>{
 const db=database();db.readSnapshot=async fn=>fn({query:async sql=>sql.includes('org_control')?[]:sql.includes('org_assignments')?[position]:[{scope_type:'branch',scope_key:'news_media',role_key:'officer',permissions_json:'corrupt',version:1}]});await assert.rejects(resolve(db),/Invalid stored/);
});

test('Safe persisted citizen features survive while accidental staff grants on User/VIP are removed',async()=>{
 const base={...DEFAULT_RANKS[0],nodes:[...DEFAULT_RANKS[0].nodes,'web.mail.internal.view','web.quests.view','web.bank.staff.manage']};
 const vip={key:'vip',label:'VIP',level:20,kind:'access',nodes:['duneess.chat.colors','web.accounts.assign']};
 const result=await organisationRuntimeAccess(database({assignments:[]}),user,{registry:NODES,basicRank:base,legacyRanks:[vip],clock:()=>10});
 assert(result.nodes.includes('web.mail.internal.view'));assert(result.nodes.includes('web.quests.view'));assert(result.nodes.includes('duneess.chat.colors'));assert(result.ranks.includes('vip'));assert(!result.nodes.includes('web.bank.staff.manage'));assert(!result.nodes.includes('web.accounts.assign'));
});
test('Citizen ranks cannot retain staff powers through CP aliases, ticket scopes or native administration',async()=>{
 const unwanted=['cp.community.manage','web.tickets.dev','web.tickets.sales','web.forum.admin','dune.items.give','dunelobby.admin','dunelobby.build','dunestaff.fly','dunestaff.vanish','dunestaff.vanish.see'];
 const base={...DEFAULT_RANKS[0],nodes:[...DEFAULT_RANKS[0].nodes,...unwanted]};
 const result=await organisationRuntimeAccess(database({assignments:[]}),user,{registry:NODES,basicRank:base,legacyRanks:[],clock:()=>10});
 for(const node of unwanted)assert(!result.nodes.includes(node),node);
 assert(result.nodes.includes('dunelobby.visit'));assert(result.nodes.includes('duneess.basics'));
});
