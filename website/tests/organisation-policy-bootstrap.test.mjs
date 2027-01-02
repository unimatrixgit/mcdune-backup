import test from 'node:test';import assert from 'node:assert/strict';
import {bootstrapPolicies} from '../scripts/bootstrap-organisation-policies.mjs';
const actorId='11111111-1111-4111-8111-111111111111';
function fixture({principal='owner',auditFail=false}={}){
 const policies=new Map(),events=[];const tx={async first(sql,args){if(sql.includes('JOIN org_control_principals'))return principal?{id:actorId,principal_kind:principal}:null;if(sql.includes('FROM org_scope_versions'))return {version:1};if(sql.includes('FROM org_role_policies'))return policies.get(args.join(':'))||null;throw Error(sql);},async query(sql,args){if(sql.startsWith('INSERT INTO org_role_policies'))policies.set(args.slice(0,3).join(':'),{version:1,nodes:args[3]});if(sql.startsWith('INSERT INTO org_assignment_events')){if(auditFail)throw Error('audit failure');events.push(args);}}};
 return {policies,events,db:{async transaction(fn){const before=new Map(policies),count=events.length;try{return await fn(tx);}catch(e){policies.clear();for(const [k,v]of before)policies.set(k,v);events.length=count;throw e;}}}};
}
test('Policy plan does not mutate a database and requires a valid control actor ID',async()=>{
 const plan=await bootstrapPolicies(null,{actorId});assert.equal(plan.templates.length,22);assert.equal(plan.applied,false);assert.equal(plan.permissionsChanged,false);await assert.rejects(bootstrapPolicies(null,{actorId:'owner'}));
});
test('Policy baseline is audited and idempotent without overwriting a custom policy',async()=>{
 const f=fixture();f.policies.set('branch:news_media:officer',{version:8,nodes:'custom'});
 const result=await bootstrapPolicies(f.db,{actorId,apply:true});assert.equal(result.created,21);assert.equal(result.retained,1);assert.equal(f.events.length,21);assert.equal(f.policies.get('branch:news_media:officer').nodes,'custom');
 const again=await bootstrapPolicies(f.db,{actorId,apply:true});assert.equal(again.created,0);assert.equal(again.retained,22);assert.equal(f.events.length,21);
});
test('Missing principal and failed auditing cannot leave partial policy mappings',async()=>{
 const denied=fixture({principal:null});await assert.rejects(bootstrapPolicies(denied.db,{actorId,apply:true}),/principal/);assert.equal(denied.policies.size,0);
 const failed=fixture({auditFail:true});await assert.rejects(bootstrapPolicies(failed.db,{actorId,apply:true}),/audit/);assert.equal(failed.policies.size,0);
});
