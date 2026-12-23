import test from 'node:test';
import assert from 'node:assert/strict';
import {readFile} from 'node:fs/promises';
import {runInNewContext} from 'node:vm';

test('Reputation deep links retain their view through both clan shells',async()=>{
 const source=await readFile(new URL('../control-panel/public/cp-v2/v2.js',import.meta.url),'utf8');
 const start=source.indexOf('function workspaceHash('),end=source.indexOf('function go(',start);
 assert(start>=0&&end>start);
 const context={URLSearchParams};runInNewContext(source.slice(start,end),context);
 assert.equal(context.workspaceHash('quests','quests','#quests/quests?xp=pol&view=missions&unexpected=1'),'#quests/quests?xp=pol&view=missions');
 assert.equal(context.workspaceHash('clan','clan-overview','#quests/quests?xp=pol'),'#clan/clan-overview');
 assert.match(source,/history\.replaceState\(null,'',workspaceHash\(w\.id,item\.id,location\.hash\)\)/);
 const shell=await readFile(new URL('../ops/clan-cp-shell.js',import.meta.url),'utf8');
 const frame={src:'',setAttribute(){},addEventListener(){}};
 const listeners={},hash={hash:'#quests/quests?xp=pol&view=missions&unexpected=1'};
 const writes=[];
 runInNewContext(shell,{URLSearchParams,document:{getElementById:()=>frame},window:{addEventListener:(type,fn)=>{listeners[type]=fn;}},location:hash,history:{replaceState:(_a,_b,url)=>writes.push(url)}});
 assert.equal(frame.src,'https://cp.dunerealms.com/clan-cp#quests/quests?xp=pol&view=missions');
 listeners.message({origin:'https://cp.dunerealms.com',source:frame.contentWindow,data:{type:'dune-clan-route',workspace:'quests',page:'quests'}});
 assert.deepEqual(writes,[]);
 hash.hash='#clan/clan-overview?xp=pol';listeners.hashchange();
 assert.equal(frame.src,'https://cp.dunerealms.com/clan-cp#clan/clan-overview');
});
