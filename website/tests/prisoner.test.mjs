import test from 'node:test';
import assert from 'node:assert/strict';
import {phase,WEEK} from '../node/prisoner.mjs';
test('seven days then require new House',()=>{
 assert.equal(WEEK,7*24*3600000);
 assert.equal(phase(null,0),'FREE');
 assert.equal(phase({until_ms:WEEK},WEEK-1),'PRISONER');
 assert.equal(phase({until_ms:WEEK},WEEK),'RESELECT');
});
import {createHouseSelection,HOUSES} from '../node/house-selection.mjs';
test('prisoner cannot choose until release, then gets a fresh selector',async()=>{
 const db={query:async sql=>sql.includes('site_accounts')?[{id:'a',role:'member'}]:[{faction:HOUSES[0].id,version:4,minecraft_uuid:'p'}]};
 let state='PRISONER';
 const service=createHouseSelection(db,{}, {jailStatus:async()=>state});
 const held=await service.read('p');
 assert.equal(held.race,'PRISONER');
 assert.equal(held.homeWorld,'salusa_secundus');
 assert.deepEqual(held.choices,[]);
 state='RESELECT';
 const released=await service.read('p');
 assert.equal(released.selection,null);
 assert.deepEqual(released.choices,HOUSES);
});
