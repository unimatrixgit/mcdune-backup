import test from 'node:test';import assert from 'node:assert/strict';
import {nativeAgentIdentity} from '../node/organisation-native-projection.mjs';
import {defaultOrganisationPolicies} from '../node/organisation-default-policies.mjs';
const user={id:'account',username:'staff'};
test('Central staff retains ticket department access but not native user/permission administration',()=>{
 const access={rank:'org_executive',ranks:['user','org_executive'],nodes:['web.tickets.admin','web.tickets.staff','web.tickets.support','web.tickets.sales','web.luckperms.edit'],organisation:{mode:'active',assignments:[]}};
 const result=nativeAgentIdentity(user,access);assert.deepEqual(result.permissions,['web.tickets.staff','web.tickets.support','web.tickets.sales']);assert.equal(result.nativePermissionManagement,false);assert.equal(access.nodes.length,5);
});
test('Existing legacy access and verified Dev service payload remain unchanged',()=>{
 const access={rank:'network_admin',ranks:['network_admin'],nodes:['web.tickets.admin','web.luckperms.edit']};assert.deepEqual(nativeAgentIdentity(user,access).permissions,access.nodes);assert.equal(nativeAgentIdentity(user,access).nativePermissionManagement,undefined);
});
test('Native ticket tags are present for existing support, sales, technical and legal adapters',()=>{
 const policies=defaultOrganisationPolicies(),officer=key=>policies.find(p=>p.scopeKey===key&&p.role==='officer').nodes;
 for(const [key,node]of [['customer_support','web.tickets.support'],['sales_accounts','web.tickets.sales'],['it_operations','web.tickets.network'],['engineering','web.tickets.dev'],['legal_compliance','web.tickets.legal']])assert(officer(key).includes(node));
});

test('protected organisation Owner retains the central Support Administration entitlement',()=>{const access={rank:'org_owner_ceo',ranks:['user','org_owner_ceo'],nodes:['web.tickets.admin','web.tickets.staff','web.forum.admin','web.luckperms.edit'],organisation:{mode:'active'}};assert.deepEqual(nativeAgentIdentity(user,access).permissions,['web.tickets.admin','web.tickets.staff']);assert.equal(nativeAgentIdentity(user,{...access,nodes:['web.tickets.staff']}).permissions.includes('web.tickets.admin'),false);});
