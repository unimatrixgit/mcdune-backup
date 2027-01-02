import test from 'node:test';
import assert from 'node:assert/strict';
import {readFile} from 'node:fs/promises';
import {LocalD1} from './d1-adapter.mjs';
import {createPanel} from '../control-panel/server.mjs';
import {panelBodyLimit} from '../control-panel/request-limits.mjs';
import {nativeServiceAccess,NATIVE_SERVICES} from '../control-panel/public/cp-v2/cp-v2-native-services.mjs';

test('dedicated User workspaces and the kit receipt dependency are served by the actual CP router',async()=>{
 const db=new LocalD1(),app=createPanel(db);try{
  for(const file of ['user-service.html','user-service-entry.mjs','user-service.css','kit-receipt-status.mjs'])assert.equal((await app(new Request('https://cp.dunerealms.com/'+file))).status,200,file);
  const html=await (await app(new Request('https://cp.dunerealms.com/user-service.html'))).text();assert.doesNotMatch(html,/v2\/v2\.js|src="\/panel\.js"|id="portals"/);
 }finally{db.close();}
});
test('internal mail requires authentication without imposing a Minecraft or game permission requirement',()=>{
 const spec=NATIVE_SERVICES['shared-inbox'];assert.equal(nativeServiceAccess(null,spec),false);assert.equal(nativeServiceAccess({username:'official_service',permissions:[]},spec),true);
 assert.equal(nativeServiceAccess({username:'user',permissions:[]},NATIVE_SERVICES['kits-exchange']),false);assert.equal(nativeServiceAccess({username:'user',permissions:['web.menu.inventory']},NATIVE_SERVICES['kits-exchange']),true);
});
test('portrait transport permits the existing 2 MB file contract and retains tighter ordinary request bounds',()=>{
 assert.equal(panelBodyLimit('POST','/api/account/avatar'),2*1024*1024+65536);
 assert.equal(panelBodyLimit('POST','/api/account/profile'),65536);assert.equal(panelBodyLimit('GET','/api/account/avatar'),65536);
 assert.equal(panelBodyLimit('POST','/api/internal-mail/messages/send'),32*1024*1024);assert.equal(panelBodyLimit('POST','/api/ban-evidence'),7*1024*1024);
});
test('the standalone adapter only loads its fixed service allowlist and retains existing client modules',async()=>{
 const source=await readFile(new URL('../control-panel/public/user-service-entry.mjs',import.meta.url),'utf8');assert.match(source,/modules:\['\.\/internal-mail\.mjs'\]/);assert.match(source,/modules:\['\.\/kit-market\.mjs'\]/);assert.match(source,/if\(!spec\)throw/);assert.doesNotMatch(source,/import\([^)]*searchParams/);
});

test('Clan and Company emblem uploads use the image allowance without widening unrelated endpoints',()=>{const id='c434d560-fab5-4df6-b67a-4456adf823e7';for(const kind of ['clan','company']){assert.equal(panelBodyLimit('POST','/api/'+kind+'-emblems/'+id),2097152);assert.equal(panelBodyLimit('GET','/api/'+kind+'-emblems/'+id),65536);assert.equal(panelBodyLimit('POST','/api/'+kind+'-emblems/not-an-id'),65536);}assert.equal(panelBodyLimit('POST','/api/companies/deeds'),65536);});
