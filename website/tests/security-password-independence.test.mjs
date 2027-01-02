import test from 'node:test';
import assert from 'node:assert/strict';
import {readFileSync} from 'node:fs';
import vm from 'node:vm';
import {createUserAPI} from '../control-panel/public/cp-v2/cp-v2-user-api.mjs';

function mount(fetcher){
 const nodes=[];
 function el(tag,text){const n={tag,textContent:text||'',children:[],disabled:false,value:'',append(...v){this.children.push(...v);},replaceChildren(...v){this.children=v;},setAttribute(){},querySelectorAll(){return [];},reset(){},remove(){}};nodes.push(n);return n;}
 const source=readFileSync(new URL('../control-panel/public/cp-v2/cp-v2-security.mjs',import.meta.url),'utf8').replace(/^import .*;\r?\n/gm,'').replaceAll('export ','');
 const context=vm.createContext({el,createUserAPI,AbortController,createCPV2Page(){return {root:el('main')};}});
 vm.runInContext(source,context);context.mountSecurity(el('div'),{fetcher});
 return nodes;
}
const flush=()=>new Promise(resolve=>setImmediate(resolve));

test('password fields work after authenticated session even while notification request stalls or fails',async()=>{
 let failEmail;const writes=[];
 const nodes=mount(async(path,init)=>{
  if(path==='/api/auth/session')return Response.json({authenticated:true});
  if(path==='/api/account/email')return new Promise(resolve=>{failEmail=()=>resolve(Response.json({message:'Email service unavailable'},{status:503}));});
  if(path==='/api/auth/password'){writes.push(JSON.parse(init.body));return Response.json({ok:true});}
  return Response.json({message:'Unavailable'},{status:503});
 });
 await flush();const fields=nodes.find(n=>n.tag==='fieldset'),form=nodes.find(n=>n.tag==='form');
 assert.equal(fields.disabled,false,'email loading must not lock website password');
 failEmail();await flush();assert.equal(fields.disabled,false,'email failure must not lock website password');
 const [current,fresh,consent]=nodes.filter(n=>n.tag==='input');current.value='temporary';fresh.value='chosen';consent.checked=true;
 await form.onsubmit({preventDefault(){}});
 assert.deepEqual(writes,[{currentPassword:'temporary',newPassword:'chosen'}]);assert.equal(fields.disabled,false);
});

test('password form remains disabled for signed-out visitors',async()=>{
 const nodes=mount(async path=>Response.json(path==='/api/auth/session'?{authenticated:false}:{message:'Unavailable'},{status:path==='/api/auth/session'?200:503}));
 await flush();assert.equal(nodes.find(n=>n.tag==='fieldset').disabled,true);
});
