import test from 'node:test';
import assert from 'node:assert/strict';
import {readFileSync,existsSync} from 'node:fs';
import {runInNewContext} from 'node:vm';
const source=readFileSync(new URL('../control-panel/public/cp-v2/v2.js',import.meta.url),'utf8');
const registry=source.slice(0,source.indexOf(';const art='));
const menu=runInNewContext(registry+';menu');
test('every workspace can build its menu and Git entries stay inside unified DuneForge',()=>{
 let pages=0;
 for(const workspace of menu.workspaces)for(const group of workspace.groups)for(const item of group.items){assert.ok(item,'Menu array contains an empty entry');assert.equal(typeof item.id,'string');assert.ok(item.label);if(item.id.startsWith('git-')){assert.equal(workspace.id,'forge');assert.equal(group.label,'DuneGit');}pages++;}
 assert.deepEqual(Array.from(menu.workspaces,w=>w.id),['realm','clan','bureau','forge','politics','post','bank','market','quests','kits','events']);assert.ok(pages>0);
});
test('Company Directorate and Postbank administration remain registered',()=>{
 const items=menu.workspaces.flatMap(w=>w.groups.flatMap(g=>g.items));for(const id of ['company-management','bank-dashboard','bank-audit','company-finance'])assert.ok(items.some(x=>x.id===id));
});
test('unified Forge uses its reviewed adapter and does not revive the retired Git-admin module',()=>{
 assert.equal(existsSync(new URL('../control-panel/public/cp-v2/cp-v2-git-admin.mjs',import.meta.url)),false);
 const server=readFileSync(new URL('../control-panel/server.mjs',import.meta.url),'utf8');assert.doesNotMatch(server,/\/v2\/cp-v2-git-admin/);assert.match(server,/\/v2\/cp-v2-forge-pages\.mjs/);
});


test('personal bank appears once directly below correspondence with existing access controls',()=>{
 const realm=menu.workspaces.find(w=>w.id==='realm'),group=realm.groups.find(g=>g.items.some(i=>i.id==='shared-inbox'));
 const index=group.items.findIndex(i=>i.id==='shared-inbox'),bank=group.items[index+1];assert.equal(bank.id,'personal-bank');assert.equal(bank.label,'My bank account');assert.equal(bank.dashboardOnly,undefined);assert.equal(bank.viewPermission,'web.cp.v2.personal.bank.view');assert.equal(realm.groups.flatMap(g=>g.items).filter(i=>i.id==='personal-bank').length,1);
});
test('shop administration opens the native commerce login in a separate tab',()=>{
 const item=menu.workspaces.find(w=>w.id==='bureau').groups.flatMap(g=>g.items).find(i=>i.id==='shop-admin');assert.equal(item.href,'https://shop.dunerealms.com/admin/');assert.equal(item.target,'_blank');assert.ok(item.viewPermission);
});

test('the CP workspace switch names DuneForge consistently and keeps its existing route',()=>{
 const start=source.indexOf('function renderComfortNavigation('),end=source.indexOf('\nif(parent',start);
 assert(start>=0&&end>start);const calls=[],bar={children:[],replaceChildren(){this.children=[];},append(...children){this.children.push(...children);}};
 const element=(tag,cls,text)=>({tag,cls,text,children:[],setAttribute(){},append(...children){this.children.push(...children);}});
 const execute=workspaces=>{runInNewContext(source.slice(start,end)+';renderComfortNavigation("forge");',{
  menu:{workspaces},document:{querySelector:selector=>selector==='.comfort-workspaces'?bar:null},el:element,go:id=>calls.push(id),
 });return bar.children.filter(node=>node.tag==='button');};
 const buttons=execute(menu.workspaces),forge=buttons.find(button=>button.text==='DuneForge');
 assert(forge);assert(!buttons.some(button=>button.text==='Development'));forge.onclick();assert.deepEqual(calls,['forge']);
 assert(!execute(menu.workspaces.filter(workspace=>workspace.id!=='forge')).some(button=>button.text==='DuneForge'));
});
