import test from 'node:test';
import assert from 'node:assert/strict';
import {createKeyGeneratorDesign} from '../control-panel/public/cp-v2/cp-v2-key-generator.mjs';
import {MASTER_KEY_TEMPLATES} from '../control-panel/public/jarvis-master-keys.mjs';
class Element{
 constructor(tag){this.tagName=tag.toUpperCase();this.children=[];this.textContent='';this.attributes={};}
 append(...nodes){this.children.push(...nodes);}
 replaceChildren(...nodes){this.children=nodes;this._value=undefined;}
 setAttribute(k,v){this.attributes[k]=v;}
 get value(){return this._value??(this.tagName==='SELECT'?this.children[0]?.value:'')??'';}
 set value(v){this._value=v;}
 get selectedOptions(){return this.children.filter(n=>n.value===this.value);}
 reportValidity(){return true;}
 remove(){}
}
const all=n=>[n,...n.children.flatMap(all)];
const settle=()=>new Promise(r=>setImmediate(r));
test('issued form locks; New instruction clears fields and uses a fresh reference',async()=>{
 const before=globalThis.document;globalThis.document={createElement:t=>new Element(t)};const calls=[];
 try{const root=createKeyGeneratorDesign({fetcher:async(path,options)=>{
  if(options?.method==='POST'){calls.push(JSON.parse(options.body));return Response.json({code:'CLAN-ADM-'+'A'.repeat(48),status:'available'});}
  return Response.json({recipient:'Owner',templates:MASTER_KEY_TEMPLATES.map(t=>({...t,actions:t.actions.map(a=>({...a,available:a.webIssue===true}))}))});
 }});await settle();const find=(tag,text)=>all(root).find(n=>n.tagName===tag&&n.textContent===text),field=label=>all(root).find(n=>n.attributes['aria-label']===label),form=all(root).find(n=>n.tagName==='FORM');
 const submit=async()=>{all(form).find(n=>n.type==='checkbox').checked=true;await form.onsubmit({preventDefault(){}});};
 field('Ban / support ticket ID').value='402';await submit();assert.equal(calls.length,1);assert.equal(field('Ban / support ticket ID').disabled,true);assert.equal(all(form).find(n=>n.tagName==='BUTTON'&&n.textContent==='Generate key').disabled,true);assert.equal(find('BUTTON','New instruction').hidden,false);
 field('Ban / support ticket ID').value='403';await submit();assert.equal(calls.length,1,'locked instruction cannot be changed or resubmitted');
 find('BUTTON','New instruction').onclick();assert.equal(field('Ban / support ticket ID').value,'');assert.equal(field('Ban / support ticket ID').disabled,false);field('Ban / support ticket ID').value='403';await submit();assert.equal(calls.length,2);assert.notEqual(calls[0].requestId,calls[1].requestId);assert.equal(calls[1].values.ticketId,'403');root.dispose();
 }finally{globalThis.document=before;}
});
