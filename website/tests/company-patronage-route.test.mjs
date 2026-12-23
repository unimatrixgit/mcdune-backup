import test from 'node:test';
import assert from 'node:assert/strict';
import {readFile} from 'node:fs/promises';
import vm from 'node:vm';
import {companyPage,COMPANY_MENU} from '../control-panel/public/cp-v2/cp-v2-company-navigation.mjs';
import {organisationPage,organisationMenuItems} from '../control-panel/public/cp-v2/cp-v2-organisation-navigation.mjs';
test('Company patronage is reachable through the outer shell and both navigation formats',async()=>{
 const source=await readFile(new URL('../ops/company-cp-shell.js',import.meta.url),'utf8');
 for(const route of ['patronage','company-patronage']){
  const frame={src:'',addEventListener(){}};
  vm.runInNewContext(source,{URL,Set,document:{querySelector:()=>frame},location:{href:'https://corp.dunerealms.com/#company/'+route,hash:'#company/'+route},window:{addEventListener(){}}});
  assert.equal(new URL(frame.src).hash,'#company/'+route);
  assert.equal(organisationPage(new URL(frame.src).hash),'patronage');
  assert.equal(companyPage('#company/'+route),'patronage');
 }
 assert.ok(COMPANY_MENU.some(([id])=>id==='patronage'));
 assert.ok(organisationMenuItems('company').some(item=>item.href==='https://corp.dunerealms.com/#company/patronage'));
});
