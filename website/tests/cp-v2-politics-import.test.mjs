import test from 'node:test';import assert from 'node:assert/strict';import {readFileSync} from 'node:fs';import {runInNewContext} from 'node:vm';
import {POLITICS_PAGES} from '../control-panel/public/cp-v2/cp-v2-politics-pages.mjs';import {NATIVE_SERVICES,nativeServiceURL,nativeServiceAccess} from '../control-panel/public/cp-v2/cp-v2-native-services.mjs';
test('existing political pages retain their own fixed destination and game-access requirement',()=>{
 assert.equal(nativeServiceAccess({permissions:[]},NATIVE_SERVICES.politics),false);assert.equal(nativeServiceAccess({permissions:['web.menu.game']},NATIVE_SERVICES.politics),true);
 for(const id of Object.keys(POLITICS_PAGES)){const url=new URL(nativeServiceURL('politics',{initialTab:id}));assert.equal(url.searchParams.get('service'),'politics');assert.equal(url.hash,'#'+id);}
 assert.equal(new URL(nativeServiceURL('politics',{initialTab:'https://outside.test'})).hash,'#landsraad');
});
test('political bookmarks resolve to the independent V2 sidebar workspace',()=>{
 const source=readFileSync(new URL('../control-panel/public/cp-v2/v2.js',import.meta.url),'utf8'),menu=source.slice(0,source.indexOf(';const art=')),resolver=source.slice(source.indexOf('function legacyRoute('),source.indexOf('let cpReady='));const resolve=runInNewContext(menu+';'+resolver+';legacyRoute');for(const id of Object.keys(POLITICS_PAGES))assert.equal(resolve(id).wid,'politics');
 const entry=readFileSync(new URL('../control-panel/public/user-service-entry.mjs',import.meta.url),'utf8');assert.match(entry,/modules:\['\.\/politics\.mjs'\]/);assert.match(entry,/destinations\['#'\+page\]=politicsDestination\('politics',page\)/);
});
