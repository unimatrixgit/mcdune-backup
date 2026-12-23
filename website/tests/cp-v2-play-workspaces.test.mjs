import {test} from 'node:test';import assert from 'node:assert/strict';
import {visibleCPItem} from '../control-panel/public/cp-v2/cp-v2-access.mjs';import {nativeServiceURL} from '../control-panel/public/cp-v2/cp-v2-native-services.mjs';
test('play workspaces require their real game, quest, inventory and mailbox permissions',()=>{
 const empty={permissions:[]},game={permissions:['web.menu.game']};
 for(const workspace of ['clan','quests','kits','events'])assert.equal(visibleCPItem(empty,workspace,{id:'overview'}),false);
 assert.equal(visibleCPItem(game,'clan',{id:'clan-overview'}),true);assert.equal(visibleCPItem(game,'clan',{id:'clan-mail'}),false);
 assert.equal(visibleCPItem(game,'quests',{id:'quests'}),false);assert.equal(visibleCPItem({permissions:['web.quests.view']},'quests',{id:'quests'}),true);
 assert.equal(visibleCPItem({permissions:['web.menu.inventory']},'kits',{id:'kits-exchange'}),true);
});
test('clan submenus select bounded existing services and own-clan views',()=>{
 const roster=new URL(nativeServiceURL('clans',{initialTab:'roster'}));assert.equal(roster.searchParams.get('own'),'1');assert.equal(roster.searchParams.get('view'),'roster');
 const directory=new URL(nativeServiceURL('clans',{initialTab:'directory'}));assert.equal(directory.searchParams.has('own'),false);
 const tailor=new URL(nativeServiceURL('clan-operations',{initialTab:'clan-kits'}));assert.equal(tailor.searchParams.get('service'),'clan');assert.equal(tailor.hash,'#clan-kits');
 for(const initialTab of ['https://outside.example','../private','clan-settings']){const url=new URL(nativeServiceURL('clan-operations',{initialTab}));assert.equal(url.origin,'https://cp.dunerealms.com');assert.equal(url.hash,'#clan-shops');}
});
