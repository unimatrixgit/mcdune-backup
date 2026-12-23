import test from 'node:test';
import assert from 'node:assert/strict';
import {readFile} from 'node:fs/promises';
import {createPanel} from '../control-panel/server.mjs';
import {LocalD1} from './d1-adapter.mjs';
import {QUEST_CATEGORIES,OTHER_CATEGORY} from '../control-panel/public/cp-v2/cp-v2-quest-categories.mjs';

test('real CP routes serve all authored arc PNGs with correct GET and HEAD semantics',async()=>{
 const db=new LocalD1(),app=createPanel(db),origin='https://cp.dunerealms.com';
 try{
  for(const category of [...QUEST_CATEGORIES,OTHER_CATEGORY])for(const kind of ['icon','banner']){
   const name=category.id+'-'+kind+'.png',url=origin+'/v2/art/quests/'+name;
   const response=await app(new Request(url));assert.equal(response.status,200,name);assert.equal(response.headers.get('content-type'),'image/png');assert.equal(response.headers.get('x-content-type-options'),'nosniff');
   assert.deepEqual(Buffer.from(await response.arrayBuffer()),await readFile(new URL('../control-panel/public/cp-v2/art/quests/'+name,import.meta.url)));
   const head=await app(new Request(url,{method:'HEAD'}));assert.equal(head.status,200);assert.equal(head.headers.get('content-type'),'image/png');assert.equal(await head.text(),'');
  }
  assert.equal((await app(new Request(origin+'/cp-v2/art/quests/arrival-icon.png'))).status,200);
  const post=await app(new Request(origin+'/v2/art/quests/arrival-icon.png',{method:'POST'}));assert.equal(post.status,405);
  for(const path of ['/v2/art/quests/unknown-icon.png','/v2/art/quests/arrival-icon.png.js','/v2/art/quests/arrival%2Ficon.png','/v2/art/quests/../../server.mjs'])assert.equal((await app(new Request(origin+path))).status,404,path);
 }finally{db.close();}
});
