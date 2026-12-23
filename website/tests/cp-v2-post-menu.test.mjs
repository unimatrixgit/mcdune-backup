import test from 'node:test';
import assert from 'node:assert/strict';
import {readFile} from 'node:fs/promises';
import {mailboxMenu,loadMailboxMenu} from '../control-panel/public/cp-v2/cp-v2-post-menu.mjs';
import {POST_IMPORTS} from '../control-panel/public/cp-v2/cp-v2-post-pages.mjs';
import {nativeServiceURL} from '../control-panel/public/cp-v2/cp-v2-native-services.mjs';

test('left Post menu contains exactly the authorised inboxes, followed by Request inbox',()=>{
 const data={eligible:true,clan:{name:'House Unimatrix'},faction:{name:'House Korenholt'},imperial:true,staff:true};
 const items=mailboxMenu(data);assert.deepEqual(items.map(row=>row.id),['mail-inbox','clan-inbox','faction-inbox','imperial-inbox','staff-inbox','mail-request']);assert.equal(items[1].label,'Clan / Company');assert.equal(items.find(i=>i.id==='imperial-inbox').label,'Office mail');assert.equal(items[2].label,'House Korenholt');
 assert.deepEqual(mailboxMenu({eligible:true}).map(row=>row.id),['mail-inbox','mail-request']);assert.throws(()=>mailboxMenu({eligible:false}));
});
test('each inbox opens only its fixed scope and moves the redundant tabs out of the embedded client',()=>{
 for(const id of ['clan-inbox','faction-inbox','imperial-inbox','staff-inbox']){const page=POST_IMPORTS[id],url=new URL(nativeServiceURL(page.service,page));assert.equal(url.hash,'#'+id);assert.equal(url.searchParams.get('mailboxes'),'sidebar');assert.equal(url.searchParams.get('folder'),'INBOX');}
});
test('mail directory loads from the current private API without identity overrides or writes',async()=>{
 const calls=[];const items=await loadMailboxMenu({fetcher:async(path,options)=>{calls.push({path,...options});return Response.json({eligible:true,clan:null,staff:false});}});
 assert.equal(calls.length,1);assert.equal(calls[0].path,'/api/internal-mail/me');assert.equal(calls[0].method,undefined);assert.equal(calls[0].credentials,'same-origin');assert.equal(calls[0].cache,'no-store');assert.equal(items.at(-1).id,'mail-request');
 await assert.rejects(loadMailboxMenu({fetcher:async()=>Response.json({message:'Denied'},{status:403})}),/Denied/);
});
test('request-inbox workflow remains an explicit non-submitting placeholder',async()=>{
 const source=await readFile(new URL('../control-panel/public/cp-v2/cp-v2-post-pages.mjs',import.meta.url),'utf8'),branch=source.slice(source.indexOf("if(id==='mail-request')"),source.indexOf('const page=POST_IMPORTS'));
 assert.match(branch,/submit\.disabled=true/);assert.match(branch,/does not create a ticket or mailbox yet/);assert.doesNotMatch(branch,/fetch\(|request\(|\.submit\(/);
});

test('Company-only users get one organisation inbox; shared origins do not duplicate it and Royal separation adds its explicit inbox',()=>{let items=mailboxMenu({eligible:true,company:{name:'Enterprise',sharedWithClan:false,separate:false}});assert.equal(items.filter(i=>['clan-inbox','company-inbox'].includes(i.id)).length,1);assert.equal(items.find(i=>i.id==='company-inbox').label,'Clan / Company');items=mailboxMenu({eligible:true,clan:{name:'Clan'},company:{name:'Enterprise',sharedWithClan:true}});assert.equal(items.filter(i=>['clan-inbox','company-inbox'].includes(i.id)).length,1);items=mailboxMenu({eligible:true,clan:{name:'Clan'},company:{name:'Royal Enterprise',sharedWithClan:false,separate:true}});assert.equal(items.find(i=>i.id==='company-inbox').label,'Company mail');const page=POST_IMPORTS['company-inbox'];assert.equal(new URL(nativeServiceURL(page.service,page)).hash,'#company-inbox');});
