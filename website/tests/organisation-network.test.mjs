import test from 'node:test';import assert from 'node:assert/strict';
import {projectOwnershipNetwork} from '../node/organisation-network.mjs';
const owner={id:'owner',username:'Citizen',display_name:'Citizen Name'},clans=[{id:'mother',name:'House',tag:'HSE',owner_id:'owner',parent_id:null},{id:'child',name:'Child',tag:'CHD',owner_id:'other',parent_id:'mother'},{id:'other',name:'Other',tag:'OTH',owner_id:'other',parent_id:null}],companies=[{id:'company',name:'Company',slug:'com',owner_id:'owner',parent_id:null}];
test('all owned and acquired entities share the owner network; identity and permissions stay separate',()=>{const n=projectOwnershipNetwork({owner,clans,companies});assert.deepEqual(n.nodes.map(x=>x.id),['person:Citizen','clan:mother','clan:child','company:company']);assert.deepEqual(n.edges.find(e=>e.to==='clan:child'),{from:'clan:mother',to:'clan:child',kind:'subsidiary'});assert.ok(!JSON.stringify(n).includes('owner_id'));assert.ok(n.nodes.every(x=>!('permissions' in x)));});
test('office associations follow the current holder while saved positions cannot introduce foreign entities',()=>{const office={key:'emperor',name:'Emperor',art:'emperor-v1.png',holder:{username:'Citizen'},term:{expiresAt:100}};let n=projectOwnershipNetwork({owner,clans,companies,offices:[office],layout:{'office:emperor':{column:2,row:1},'clan:other':{column:0,row:0}}});assert.equal(n.nodes.at(-1).id,'office:emperor');assert.deepEqual(n.positions,{'office:emperor':{column:2,row:1}});n=projectOwnershipNetwork({owner,clans,companies,offices:[{...office,holder:{username:'Successor'}}],layout:n.positions});assert.equal(n.nodes.some(n=>n.kind==='office'),false);assert.deepEqual(n.positions,{});});
test('cycles fail closed rather than assign a false network owner',()=>{assert.throws(()=>projectOwnershipNetwork({owner,companies:[],clans:[{id:'one',owner_id:'owner',parent_id:'two'},{id:'two',owner_id:'owner',parent_id:'one'}]}),/cycle/);});
test('an institution follows its political parent into the current officeholder network',()=>{
 const order={id:'order',name:'Order',slug:'order',owner_id:'memorial',parent_id:null,parent_office:'emperor'};
 const office={key:'emperor',name:'Emperor',art:'emperor.png',holder:{username:'Citizen'},term:{expiresAt:100}};
 let n=projectOwnershipNetwork({owner,clans:[],companies:[order],offices:[office]});
 assert.ok(n.nodes.some(n=>n.id==='company:order'));
 assert.deepEqual(n.edges.find(e=>e.to==='company:order'),{from:'office:emperor',to:'company:order',kind:'ownership'});
 n=projectOwnershipNetwork({owner,clans:[],companies:[order],offices:[{...office,holder:{username:'Successor'}}]});assert.equal(n.nodes.some(n=>n.id==='company:order'),false);
});

test('canonical deed keys project companies beneath clans and clans beneath companies in the same network',()=>{
 const relations=[{child_kind:'company',child_id:'company',parent_kind:'clan',parent_id:'mother'},{child_kind:'clan',child_id:'child',parent_kind:'company',parent_id:'company'}];
 const n=projectOwnershipNetwork({owner,clans,companies:[{...companies[0],owner_id:'seller'}],relations});
 assert.ok(n.nodes.some(x=>x.id==='company:company'));assert.deepEqual(n.edges.find(e=>e.to==='company:company'),{from:'clan:mother',to:'company:company',kind:'subsidiary'});assert.deepEqual(n.edges.find(e=>e.to==='clan:child'),{from:'company:company',to:'clan:child',kind:'subsidiary'});
 assert.equal(n.nodes.some(x=>x.id==='clan:other'),false);assert.equal(n.nodes.filter(x=>x.id==='company:company').length,1);
 const old=projectOwnershipNetwork({owner:{id:'seller',username:'Seller'},clans,companies:[{...companies[0],owner_id:'seller'}],relations});assert.equal(old.nodes.some(x=>x.id==='company:company'),false);
 assert.throws(()=>projectOwnershipNetwork({owner,clans,companies,relations:[...relations,{child_kind:'clan',child_id:'mother',parent_kind:'company',parent_id:'company'}]}),/cycle/);
});
