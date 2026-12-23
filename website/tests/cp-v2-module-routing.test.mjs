import {test} from 'node:test';import assert from 'node:assert/strict';import {readdirSync} from 'node:fs';
import {createPanel} from '../control-panel/server.mjs';import {LocalD1} from './d1-adapter.mjs';
test('every shipped CP browser component is reachable through the actual panel router',async()=>{
 const db=new LocalD1(),app=createPanel(db);try{
  const files=readdirSync(new URL('../control-panel/public/cp-v2/',import.meta.url)).filter(name=>/^cp-v2-[a-z0-9-]+\.mjs$/.test(name));
  for(const prefix of ['/v2/','/cp-v2/'])for(const file of files){const response=await app(new Request('https://cp.dunerealms.com'+prefix+file));assert.equal(response.status,200,prefix+file);assert.match(response.headers.get('Content-Type'),/javascript/);assert((await response.text()).length>0,file);}
  const policy=await app(new Request('https://cp.dunerealms.com/starter-kit-policy.mjs'));assert.equal(policy.status,200);assert.match(policy.headers.get('Content-Type'),/javascript/);assert.match(await policy.text(),/STARTER_REPAIR_PARTS/);
  for(const path of ['/v2/cp-v2-missing.mjs','/v2/../server.mjs','/v2/cp-v2-..%2fserver.mjs','/v2/cp-v2-x.env'])assert.equal((await app(new Request('https://cp.dunerealms.com'+path))).status,404,path);
 }finally{db.close();}
});
