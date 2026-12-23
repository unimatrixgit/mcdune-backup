import test from 'node:test';
import assert from 'node:assert/strict';
import {filterClanDirectory} from '../control-panel/public/clan-directory-model.mjs';
test('directory searches introductions and tags, combines filters, and sorts without mutating the register',()=>{
 const clans=[{name:'Veyr',tag:'VEYR',description:'Caravan surveyors',home_world:'kaladam',member_count:5},{name:'Concord',tag:'VEIL',description:'Counsel',home_world:null,institution_key:'bene',member_count:4}];
 assert.deepEqual(filterClanDirectory(clans,{query:'surveyors',world:'kaladam',kind:'ordinary'}).map(c=>c.name),['Veyr']);
 assert.deepEqual(filterClanDirectory(clans,{query:'veil',kind:'institution'}).map(c=>c.name),['Concord']);
 assert.equal(filterClanDirectory(clans,{world:'kaladam',kind:'institution'}).length,0);
 assert.deepEqual(filterClanDirectory(clans,{sort:'members'}).map(c=>c.name),['Veyr','Concord']);
 assert.deepEqual(filterClanDirectory(clans).map(c=>c.name),['Concord','Veyr']);
 assert.equal(clans[0].name,'Veyr');
});
