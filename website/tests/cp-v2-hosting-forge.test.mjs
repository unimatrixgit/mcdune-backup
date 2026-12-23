import test from 'node:test';
import assert from 'node:assert/strict';
import {readFile} from 'node:fs/promises';
import {hostingConnectionPayload,hostingProviderLink} from '../control-panel/public/cp-v2/cp-v2-hosting.mjs';
import {safeForgeUrl} from '../control-panel/public/cp-v2/cp-v2-forge-pages.mjs';
import {applyShellHeading} from '../control-panel/public/cp-v2/cp-v2-page-template.mjs';
import {validateHostingCredentials} from '../node/hosting.mjs';
test('provider forms match the production credential contract without leaking fields into disconnects',()=>{
 for(const [provider,credentials]of [['godaddy',{key:'testkey123',secret:'testsecret123'}],['hetzner-cloud',{token:'testtoken123'}],['hetzner-robot',{username:'testuser123',password:'test password123'}]]){
  const input={...credentials,currentPassword:'website-fixture'};const payload=hostingConnectionPayload(provider,input);assert.deepEqual(validateHostingCredentials(provider,payload.credentials),credentials);assert.deepEqual(hostingConnectionPayload(provider,input,true),{provider,currentPassword:'website-fixture'});
 }
 for(const token of ['short','a b c d e f','bad\ntoken'])assert.throws(()=>hostingConnectionPayload('hetzner-cloud',{token,currentPassword:'fixture'}));
 assert.throws(()=>hostingConnectionPayload('unknown',{currentPassword:'fixture'}));
});
test('provider and repository controls reject foreign domains, userinfo and non-HTTPS links',()=>{
 assert.equal(hostingProviderLink('godaddy','https://dcc.godaddy.com/control/example.com'),'https://dcc.godaddy.com/control/example.com');
 assert.equal(safeForgeUrl('https://www.dunerealms.com/git/dev/MC'),'https://www.dunerealms.com/git/dev/MC');
 for(const value of ['http://dcc.godaddy.com/','https://dcc.godaddy.com.attacker.test/','https://me:secret@dcc.godaddy.com/'])assert.throws(()=>hostingProviderLink('godaddy',value));
 for(const value of ['https://attacker.test/git/','https://www.dunerealms.com/private','https://user:pw@www.dunerealms.com/git/'])assert.throws(()=>safeForgeUrl(value));
});
test('unified Forge menu has Dev only on the left and Git only on the right; Bureau no longer owns approvals',async()=>{
 const source=await readFile(new URL('../control-panel/public/cp-v2/v2.js',import.meta.url),'utf8');const menu=JSON.parse(source.slice('const menu='.length,source.indexOf(';')));const forge=menu.workspaces.find(w=>w.id==='forge'),bureau=menu.workspaces.find(w=>w.id==='bureau');
 assert.equal(forge.label,'DuneForge');assert.deepEqual(forge.groups.map(g=>g.label),['Dev Control','Engineering','DuneGit']);
 assert.ok(forge.groups[0].items.some(i=>i.id==='dev-new'));assert.ok(forge.groups[0].items.some(i=>i.id==='dev-approvals'));assert.ok(forge.groups[2].items.every(i=>i.id.startsWith('git-')));assert.ok(!bureau.groups.flatMap(g=>g.items).some(i=>i.id==='dev-approvals'));
 assert.match(source,/if\(w.id==='forge'\)split=groups.findIndex/);
});
test('single-banner pages remove only wrapper duplicates and retain existing-page fallback',()=>{
 assert.equal(applyShellHeading(null,{title:'Example'}),false);let removed=0;const h={},p={},image={};const hero={querySelector:s=>s==='h1'?h:s==='p'?p:image},card={querySelectorAll:()=>[{remove(){removed++;}},{remove(){removed++;}}]},content={querySelector:()=>hero};const host={closest:s=>s==='article.card'?card:content};
 assert.equal(applyShellHeading(host,{title:'Hosting Command',description:'Verified services',artwork:'nav-staff-v2.webp'}),true);assert.equal(h.textContent,'Hosting Command');assert.equal(p.textContent,'Verified services');assert.equal(removed,2);
});
