import test from 'node:test';import assert from 'node:assert/strict';
import {createHomeRelocationControl} from '../control-panel/public/cp-v2/cp-v2-home-relocation.mjs';
class Element{
 constructor(tag){this.tagName=tag.toUpperCase();this.children=[];this.textContent='';}
 append(...items){this.children.push(...items);}replaceChildren(...items){this.children=items;}setAttribute(){}
 get options(){return this.children;}get value(){return this.selectedValue??(this.tagName==='SELECT'?this.children[0]?.value||'':'');}set value(value){this.selectedValue=value;}
}
test('own-clan relocation resolves the server-provided clan ID and discards a reviewed quote when context changes',async()=>{
 const previous=globalThis.document;globalThis.document={createElement:tag=>new Element(tag)};
 try{
  const calls=[],id='aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa',other='bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb';
  const control=createHomeRelocationControl({kind:'clan',id:null,request:async url=>{calls.push(url);return{worlds:[{key:'kaladam',name:'Kaladam'}],worldKey:'kaladam',fromWorld:'Arrakduin',worldName:'Kaladam',accounts:[{id:'1',name:'Current',number:'DR1',availableMinor:'1000'}],feeMinor:'100',funding:'Owner personal accounts',quoteHash:'x'};}});
  control.setState({clan:{id},canUpgrade:true,worlds:[]});assert.equal(control.root.hidden,false);
  const buttons=control.root.children.filter(e=>e.tagName==='BUTTON');await buttons[0].onclick();assert.equal(new URL(calls[0],'https://cp.dunerealms.com').searchParams.get('id'),id);
  assert.equal(buttons[1].hidden,false);control.setState({clan:{id:other},canUpgrade:true,worlds:[]});assert.equal(buttons[1].hidden,true);assert.equal(buttons[1].disabled,true);
  await buttons[0].onclick();assert.equal(new URL(calls[1],'https://cp.dunerealms.com').searchParams.get('id'),other);
 }finally{globalThis.document=previous;}
});
