import test from 'node:test';
import assert from 'node:assert/strict';
import {NODES,accessFor} from '../node/permissions.mjs';
const db={prepare:()=>({bind:()=>({first:async()=>null})})};
test('moderation and appeal API permissions exist in rank registry',()=>{for(const node of ['web.menu.bans','web.bans.view','web.bans.manage','web.bans.tickets','web.tickets.appeals'])assert.ok(Object.hasOwn(NODES,node),node);});
test('owner can administer bans and appeals, ordinary user cannot',async()=>{const owner=await accessFor(db,{role:'owners'});const user=await accessFor(db,{role:'user'});for(const node of ['web.bans.manage','web.bans.tickets','web.tickets.appeals']){assert.ok(owner.nodes.includes(node),node);assert.ok(!user.nodes.includes(node),node);}});
