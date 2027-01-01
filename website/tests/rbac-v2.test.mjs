import test from 'node:test';
import assert from 'node:assert/strict';
import {NODES,accessFor,can,publicUser,isOwnerRank} from '../node/permissions.mjs';
const db={prepare:()=>({bind:(key)=>({first:async()=>null})})};
test('all critical CP permissions are registered',()=>{for(const key of ['web.bank.personal.view','web.bank.staff.view','web.bank.staff.manage','web.menu.game','web.menu.security','web.menu.permissions','web.ranks.manage','web.quests.manage'])assert.ok(Object.hasOwn(NODES,key),key);});
for(const role of ['owners','web_net_owner','web_network','web_net_admin','official_account','network_admin'])test(role+' receives all registered permissions',async()=>{const user={role,username:'example'};const access=await accessFor(db,user);assert.equal(isOwnerRank(role),true);assert.ok(access.nodes.includes('web.bank.staff.manage'));assert.ok(access.nodes.includes('web.ranks.manage'));assert.ok((await publicUser(db,user)).staff);assert.equal(await can(db,user,'web.bank.personal.view'),true);});
test('unknown roles are denied by default',async()=>{const access=await accessFor(db,{role:'unrecognized'});assert.equal(access.nodes.includes('web.bank.staff.manage'),false);});
test('ordinary users cannot administer the bank',async()=>{const access=await accessFor(db,{role:'user'});assert.equal(access.nodes.includes('web.bank.staff.manage'),false);});
test('multiple trusted rank assignments are combined',async()=>{const access=await accessFor(db,{role:'user',ranks:['web_net_owner']});assert.ok(access.nodes.includes('web.bank.staff.manage'));assert.deepEqual(access.ranks,['user','web_net_owner']);});
test('public session includes rank array for staff navigation',async()=>{const user=await publicUser(db,{role:'owners',username:'example'});assert.deepEqual(user.ranks,['owners']);});

test('ordinary users receive personal bank and basic portal access',async()=>{const rights=await accessFor(db,{role:'user'});assert.ok(rights.nodes.includes('web.bank.personal.view'));assert.ok(rights.nodes.includes('web.menu.security'));assert.equal(rights.nodes.includes('web.bank.staff.view'),false);});
test('staff get staff tools but not bank management',async()=>{const rights=await accessFor(db,{role:'staff'});assert.ok(rights.nodes.includes('web.tickets.staff'));assert.equal(rights.nodes.includes('web.bank.staff.manage'),false);});
test('corestaff get scoped bank staff view but not owner bank management',async()=>{const rights=await accessFor(db,{role:'corestaff'});assert.ok(rights.nodes.includes('web.bank.staff.view'));assert.equal(rights.nodes.includes('web.bank.staff.manage'),false);});
