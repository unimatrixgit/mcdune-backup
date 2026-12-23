import test from 'node:test';import assert from 'node:assert/strict';
import {readFileSync} from 'node:fs';import {runInNewContext} from 'node:vm';
import {LocalD1} from './d1-adapter.mjs';
import {memberPoliticalOffices} from '../node/member-political-offices.mjs';
import {readGovernmentOffices} from '../node/public-government.mjs';
const now=Date.parse('2026-11-15T18:00:00Z'),clock=()=>now;
function fixture(){const db=new LocalD1("CREATE TABLE site_accounts(id TEXT,username TEXT,display_name TEXT,password_hash TEXT);CREATE TABLE political_office_terms(kind TEXT,faction TEXT,office TEXT,starts_at INTEGER,expires_at INTEGER,outcome TEXT,user_id TEXT);");db.sqlite.exec("INSERT INTO site_accounts VALUES('member','CitizenQA','Citizen QA','hash'),('other','OtherQA','Other QA','hash')");const term=async({kind='house',faction='atreides',office='house_leader',starts=now-1000,expires=now+86400000,outcome='winner',user='member'}={})=>db.prepare('INSERT INTO political_office_terms VALUES(?,?,?,?,?,?,?)').bind(kind,faction,office,starts,expires,outcome,user).run();return {db,term};}

test('current political offices and seals match the public Government register',async()=>{
 const {db,term}=fixture();try{
  await term();await term({kind:'imperial',faction:'imperium',office:'emperor'});
  const data=await memberPoliticalOffices(db,{username:'citizenqa'},{clock}),publicOffices=await readGovernmentOffices(db,now);
  assert.equal(data.status,'available');assert.equal(data.records.length,2);assert.equal(data.observedAt,now);
  for(const record of data.records){const office=publicOffices.find(o=>o.key===record.key);assert.equal(record.label,office.name);assert.equal(record.seal,'https://www.dunerealms.com/assets/seals/'+office.art);assert.equal(record.startsAt,office.term.startsAt);assert.equal(record.expiresAt,office.term.expiresAt);assert.equal('userId' in record,false);assert.equal('playerUuid' in record,false);}
  assert.equal(data.records.find(r=>r.key==='emperor').seal,'https://www.dunerealms.com/assets/seals/emperor-v1.png');
 }finally{db.close();}
});

test('expired, future, no-vote and other-member terms cannot create a current office',async()=>{
 const {db,term}=fixture();try{
  await term({expires:now});await term({faction:'harkonnen',starts:now+1});await term({faction:'corrino',outcome:'no_votes'});await term({faction:'ordos',user:'other'});
  const data=await memberPoliticalOffices(db,{username:'CitizenQA',role:'seal_emperor'},{clock});assert.equal(data.status,'available');assert.deepEqual(data.records,[]);
 }finally{db.close();}
});

test('conflicting active officeholders are withheld rather than attributed to either profile',async()=>{
 const {db,term}=fixture();try{await term();await term({user:'other'});for(const username of ['CitizenQA','OtherQA'])assert.deepEqual((await memberPoliticalOffices(db,{username},{clock})).records,[]);}finally{db.close();}
});

test('disabled identities and missing office data never invent an office',async()=>{
 const {db,term}=fixture();try{await term();await db.prepare("UPDATE site_accounts SET password_hash='!disabled' WHERE id='member'").run();assert.deepEqual((await memberPoliticalOffices(db,{username:'CitizenQA'},{clock})).records,[]);}finally{db.close();}
 const missing=new LocalD1();try{const data=await memberPoliticalOffices(missing,{username:'CitizenQA'},{clock});assert.equal(data.status,'unavailable');assert.deepEqual(data.records,[]);}finally{missing.close();}
});

test('court offices use their own existing seals and labels',async()=>{
 const {db,term}=fixture();try{await term({faction:'veiled_concord',office:'reverent_mother'});await term({kind:'court',faction:'spacing_guild',office:'guild_leader'});const data=await memberPoliticalOffices(db,{username:'CitizenQA'},{clock});assert.equal(data.records.length,2);assert(data.records.some(r=>r.seal.endsWith('/veiled-concord-v1.png')));assert(data.records.some(r=>r.label==='Spacing Guild Leader'));}finally{db.close();}
});

class Node{constructor(tag){this.tagName=tag.toUpperCase();this.children=[];this._text='';}set textContent(value){this._text=String(value);this.children=[];}get textContent(){return this._text+this.children.map(n=>n.textContent).join('');}append(...nodes){this.children.push(...nodes);}replaceChildren(...nodes){this.children=[];this._text='';this.append(...nodes);}}
function renderer(){const source=readFileSync(new URL('../node/public/passport.js',import.meta.url),'utf8').replace(/^import .*;\r?\n/gm,'');return runInNewContext(source.slice(0,source.indexOf('function render(p)'))+';renderPoliticalOffices',{document:{createElement:tag=>new Node(tag),getElementById:()=>null},location:{pathname:'/people/CitizenQA'}});}
test('public profile displays current office, matching seal and term dates',()=>{
 const host=new Node('div'),render=renderer();assert.equal(render(host,{status:'available',records:[{label:'Office of the Emperor',scope:'The Imperium',seal:'https://www.dunerealms.com/assets/seals/emperor-v1.png',startsAt:now,expiresAt:now+86400000}]}),true);assert(host.textContent.includes('Office of the Emperor'));assert(host.textContent.includes('Currently in office'));assert(host.textContent.includes('Brussels'));assert.equal(host.children[0].children[0].src,'https://www.dunerealms.com/assets/seals/emperor-v1.png');assert.equal(host.children[0].children[0].alt,'Office of the Emperor seal');
});
test('profiles hide absent office sections, report outages, and reject external seal URLs',()=>{
 const host=new Node('div'),render=renderer();assert.equal(render(host,{status:'available',records:[]}),false);assert.equal(host.children.length,0);assert.equal(render(host,{status:'unavailable',records:[]}),true);assert(host.textContent.includes('temporarily unavailable'));
 render(host,{status:'available',records:[{label:'<img src=x>',scope:'The Imperium',seal:'https://evil.invalid/seal.png',startsAt:now,expiresAt:now+1000}]});assert.equal(host.children[0].children.length,1);assert(host.textContent.includes('<img src=x>'));
});
