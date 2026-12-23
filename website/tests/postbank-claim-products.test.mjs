import test from 'node:test';import assert from 'node:assert/strict';import {randomUUID} from 'node:crypto';
import {BankFixture} from './postbank-fixture.mjs';import {LocalD1} from './d1-adapter.mjs';
import {PostbankClaimProducts,CLAIM_PRODUCT_SCHEMA} from '../node/postbank-claim-products.mjs';
import {PostbankPayments,standardCycle} from '../node/postbank-payments.mjs';
import {PostbankService} from '../node/postbank-service.mjs';import {entityId} from '../node/postbank-authority.mjs';import {BANK_VERSION} from '../node/postbank-catalogue.mjs';
async function fixture(){
 const bank=new BankFixture();for(const sql of CLAIM_PRODUCT_SCHEMA)await bank.query(sql);
 const central=new LocalD1('CREATE TABLE site_clans(id TEXT,name TEXT,owner_id TEXT,active INTEGER);CREATE TABLE site_clan_members(clan_id TEXT,user_id TEXT,minecraft_uuid TEXT,clan_role TEXT);CREATE TABLE site_game_links(user_id TEXT,minecraft_uuid TEXT);CREATE TABLE site_clan_institutions(clan_id TEXT,institution_key TEXT);');
 const clanId=randomUUID(),user={id:randomUUID(),username:'Owner'},mc=randomUUID(),entity={id:entityId('clan',clanId),kind:'clan',key:clanId,name:'House'};let revoked=false;
 central.sqlite.prepare('INSERT INTO site_clans VALUES(?,?,?,1)').run(clanId,'House',user.id);central.sqlite.prepare('INSERT INTO site_clan_members VALUES(?,?,?,?)').run(clanId,user.id,mc,'owner');central.sqlite.prepare('INSERT INTO site_game_links VALUES(?,?)').run(user.id,mc);
 const person={id:entityId('person',user.id),kind:'person',key:user.id,name:'Owner'};const authority=async()=>({entities:[{...entity,canView:true,canActivate:!revoked,canPay:!revoked},{...person,canView:true,canActivate:!revoked,canPay:!revoked}]});
 await new PostbankService(bank,authority).activate(user,{entityId:entity.id,packageKey:'pb_connect',termsVersion:BANK_VERSION,accepted:true,requestId:randomUUID()});
 await new PostbankService(bank,authority).activate(user,{entityId:person.id,packageKey:'pb_flow',termsVersion:BANK_VERSION,accepted:true,requestId:randomUUID()});const source=await bank.first("SELECT * FROM pb_accounts WHERE type_code='102'");await bank.query('UPDATE pb_accounts SET balance_minor=20000 WHERE id=?',[source.id]);
 const tax=await bank.query("INSERT INTO pb_accounts(system_key,type_code,display_name,balance_minor,state,created_at) VALUES('sys_tax_treasury','979','Tax',0,'active',1)");
 const service=new PostbankClaimProducts(central,bank,authority,{readRegistry:async()=>({organisationId:clanId,tier:'BC_T0'})});
 const input=async(targetCode)=>{const quote=await service.quote(user,clanId);return {clanId,sourceAccount:String(source.id),requestId:randomUUID(),expectedRevision:quote.revision,targetTier:targetCode||quote.targets[0].code,expectedUnlockMinor:quote.targets.find(r=>r.code===(targetCode||quote.targets[0].code)).unlockMinor,tariffVersion:quote.tariffVersion,confirmed:true};};
 return {bank,central,user,clanId,source,taxId:tax.insertId,service,input,revoke(){revoked=true;},close(){bank.close();central.close();}};
}
test('claim purchase reserves immediately and settles once on the four-hour tick',async()=>{const f=await fixture();try{
 const input=await f.input(),result=await f.service.purchase(f.user,input);assert.equal(result.tier,'BC_T1');assert.equal(result.reserved,'40.00');
 assert.equal((await f.bank.first('SELECT balance_minor FROM pb_accounts WHERE id=?',[f.source.id])).balance_minor,20000);
 assert.equal((await f.bank.first('SELECT balance_minor FROM pb_accounts WHERE id=?',[f.taxId])).balance_minor,0);
 assert.equal((await f.service.purchase(f.user,input)).replayed,true);
 assert.equal((await f.bank.first('SELECT COUNT(*) n FROM pb_claim_purchases')).n,1);assert.equal((await f.bank.first('SELECT reserved_minor FROM pb_accounts WHERE id=?',[f.source.id])).reserved_minor,4000);assert.equal((await f.bank.first('SELECT COUNT(*) n FROM pb_entries')).n,0);const settlement=new PostbankPayments(f.bank,async()=>({entities:[]}));assert.equal((await settlement.processClaimBatches({cutoff:standardCycle().cutoff})).posted,0);assert.equal((await settlement.processClaimBatches({cutoff:standardCycle().nextAt})).posted,1);assert.equal((await settlement.processClaimBatches({cutoff:standardCycle().nextAt})).posted,0);assert.equal((await f.bank.first('SELECT balance_minor,reserved_minor FROM pb_accounts WHERE id=?',[f.source.id])).balance_minor,16000);assert.equal((await f.bank.first('SELECT SUM(amount_minor) n FROM pb_entries')).n,0);
 await assert.rejects(f.service.purchase(f.user,{...input,expectedUnlockMinor:1}),e=>e.status===409);
}finally{f.close();}});
test('stale concurrent quotes cannot unlock or charge two tiers',async()=>{const f=await fixture();try{
 const input=await f.input(),result=await Promise.allSettled([f.service.purchase(f.user,input),f.service.purchase(f.user,{...input,requestId:randomUUID()})]);assert.equal(result.filter(r=>r.status==='fulfilled').length,1);assert.equal((await f.bank.first('SELECT COUNT(*) n FROM pb_claim_purchases')).n,1);
}finally{f.close();}});
test('revocation, insufficient funds and a failed entitlement write leave no partial payment',async()=>{
 for(const mode of ['rights','funds','write']){const f=await fixture();try{const input=await f.input();if(mode==='rights')f.revoke();if(mode==='funds')await f.bank.query('UPDATE pb_accounts SET reserved_minor=19000 WHERE id=?',[f.source.id]);if(mode==='write')f.bank.sqlite.exec("CREATE TRIGGER fail_claim BEFORE INSERT ON pb_claim_entitlements BEGIN SELECT RAISE(ABORT,'injected'); END;");await assert.rejects(f.service.purchase(f.user,input));assert.equal((await f.bank.first('SELECT balance_minor FROM pb_accounts WHERE id=?',[f.source.id])).balance_minor,20000);assert.equal((await f.bank.first('SELECT balance_minor FROM pb_accounts WHERE id=?',[f.taxId])).balance_minor,0);assert.equal((await f.bank.first('SELECT COUNT(*) n FROM pb_orders')).n,0);}finally{f.close();}}
});

test('incremental upgrades update a single reserved batch and keep their own references',async()=>{const f=await fixture();try{
 await f.service.purchase(f.user,await f.input());await f.service.purchase(f.user,await f.input());
 const orders=await f.bank.query("SELECT * FROM pb_orders WHERE mode='claims'");assert.equal(orders.length,1);assert.equal(orders[0].amount_minor,10000);assert.match(orders[0].memo,/\(2\).*Oasis Settlement/);
 assert.equal((await f.bank.first('SELECT reserved_minor FROM pb_accounts WHERE id=?',[f.source.id])).reserved_minor,10000);
 const p=new PostbankPayments(f.bank,async()=>({entities:[]}));assert.equal((await p.processClaimBatches({cutoff:standardCycle().nextAt})).posted,1);assert.equal((await f.bank.first('SELECT COUNT(*) n FROM pb_entries')).n,2);assert.equal((await f.bank.first('SELECT COUNT(*) n FROM pb_claim_batch_items')).n,2);
}finally{f.close();}});
test('direct jumps sum all intermediate costs and cannot bypass charter eligibility',async()=>{const f=await fixture();try{
 const q=await f.service.quote(f.user,f.clanId),target=q.targets.at(-1);assert.equal(target.code,'BC_T3');assert.equal(target.unlockMinor,q.targets[0].unlockMinor+6000+8000);
 await assert.rejects(f.service.purchase(f.user,{...await f.input(),targetTier:'RC_T3'}),e=>e.status===409);
 const result=await f.service.purchase(f.user,await f.input('BC_T3'));assert.equal(result.tier,'BC_T3');assert.equal(result.reserved,'180.00');assert.equal((await f.service.entitlement(f.clanId)).tier,'BC_T3');
}finally{f.close();}});
test('a failed settlement retains both the unlocked capacity and its reservation',async()=>{const f=await fixture();try{
 await f.service.purchase(f.user,await f.input());await f.bank.query("UPDATE pb_accounts SET state='blocked' WHERE id=?",[f.taxId]);const p=new PostbankPayments(f.bank,async()=>({entities:[]}));assert.equal((await p.processClaimBatches({cutoff:standardCycle().nextAt})).failed,1);assert.equal((await f.bank.first('SELECT reserved_minor FROM pb_accounts WHERE id=?',[f.source.id])).reserved_minor,4000);assert.equal((await f.service.entitlement(f.clanId)).tier,'BC_T1');
 await f.bank.query("UPDATE pb_accounts SET state='active' WHERE id=?",[f.taxId]);assert.equal((await p.processClaimBatches({cutoff:standardCycle().nextAt})).posted,1);
}finally{f.close();}});

test('keyed claims select the clan payer while Basic claims cannot spend its old corporate account',async()=>{const f=await fixture();try{const corporate=await f.bank.first("SELECT * FROM pb_accounts WHERE type_code='105'");await assert.rejects(f.service.purchase(f.user,{...await f.input(),sourceAccount:String(corporate.id)}),e=>e.status===403);f.service.readCharter=async()=> 'original';await f.bank.query('UPDATE pb_accounts SET balance_minor=20000 WHERE id=?',[corporate.id]);const q=await f.service.quote(f.user,f.clanId);assert.equal(q.funding.kind,'clan');assert.equal(q.accounts[0].id,String(corporate.id));const input=await f.input();await f.service.purchase(f.user,{...input,sourceAccount:String(corporate.id)});assert.equal((await f.bank.first('SELECT reserved_minor FROM pb_accounts WHERE id=?',[corporate.id])).reserved_minor,4000);assert.equal((await f.bank.first('SELECT reserved_minor FROM pb_accounts WHERE id=?',[f.source.id])).reserved_minor,0);}finally{f.close();}});

test('legacy clan-funded batches still settle when the nullable payer field is empty',async()=>{const f=await fixture();try{f.service.readCharter=async()=> 'original';const corporate=await f.bank.first("SELECT * FROM pb_accounts WHERE type_code='105'");await f.bank.query('UPDATE pb_accounts SET balance_minor=20000 WHERE id=?',[corporate.id]);await f.service.purchase(f.user,{...await f.input(),sourceAccount:String(corporate.id)});await f.bank.query('UPDATE pb_claim_batches SET payer_entity_id=NULL');await f.bank.query('UPDATE pb_entities SET active=0 WHERE id=?',[entityId('clan',f.clanId)]);const payments=new PostbankPayments(f.bank,async()=>({entities:[]}));assert.equal((await payments.processClaimBatches({cutoff:standardCycle().nextAt})).posted,1);assert.equal((await f.bank.first('SELECT balance_minor FROM pb_accounts WHERE id=?',[corporate.id])).balance_minor,16000);}finally{f.close();}});
