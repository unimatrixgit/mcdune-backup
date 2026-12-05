import {test} from 'node:test';
import assert from 'node:assert/strict';
import {createGameRihlaAPI,ensureRihlaAccount,RIHLA_SCHEMA} from '../node/rihla.mjs';
import {BankFixture} from './postbank-fixture.mjs';
import {rihlaPostbankFixture} from './rihla-postbank-fixture.mjs';

const actor='00000000-0000-0000-0000-000000000001';
const recipient='00000000-0000-0000-0000-000000000002';
const settings={GAME_LINK_SECRET:'r'.repeat(32)};
const resolve=async id=>id===actor?{id,username:'Alice'}:id===recipient?{id,username:'Bob'}:null;
const request=(body,token=settings.GAME_LINK_SECRET)=>new Request('https://example.test/internal/game/rihla',{
 method:'POST',headers:{Authorization:'Bearer '+token,'Content-Type':'application/json'},body:JSON.stringify(body)
});

test('Rihla native quote uses current linked actors and central integer tax',async()=>{
 const handle=createGameRihlaAPI(null,{},settings,{resolve});
 for(const [amount,tax] of [['3000.00','3000'],['3000.01','15001'],['0.01','1']]){
  const response=await handle(request({action:'quote',uuid:actor,recipientUuid:recipient,amount}));
  assert.equal(response.status,200);
  const quote=await response.json();
  assert.equal(quote.taxMinor,tax);
  assert.equal(quote.recipientName,'Bob');
 }
 assert.equal((await handle(request({action:'quote',uuid:actor,recipientUuid:actor,amount:'1'}))).status,400);
 assert.equal((await handle(request({action:'read',uuid:actor,ownerId:recipient}))).status,400);
 assert.equal((await handle(request({action:'read',uuid:actor},'invalid'))).status,401);
 assert.equal((await handle(request({action:'read',uuid:'00000000-0000-0000-0000-000000000003'}))).status,403);
});

test('native statement binds all owner predicates to the linked account and preserves minor units',async()=>{
 const tx={
  first:async(sql,args)=>{
   assert.deepEqual(args,[actor]);
   return sql.includes('SUM(')?{total_minor:'250'}:
    {account_number:'RIA-OWNER',balance_minor:'9007199254740993',reserved_minor:'200'};
  },
  query:async(sql,args)=>{
   if(sql.startsWith('INSERT')){assert.equal(args[0],actor);return;}
   assert.deepEqual(args,[actor,actor]);
   return [{transaction_number:'RIA-TRANSFER',sender_id:recipient,sender_name:'Bob',
    recipient_name:'Alice',amount_minor:'250',tax_minor:'3',state:'created',created_at:1}];
  }
 };
 const handle=createGameRihlaAPI(null,{transaction:fn=>fn(tx)},settings,{resolve,postbank:{balance:async()=> '9007199254740993'}});
 const response=await handle(request({action:'read',uuid:actor}));
 assert.equal(response.status,200);
 assert.equal(response.headers.get('cache-control'),'no-store');
 const result=await response.json();
 assert.equal(result.availableMinor,'9007199254740993');
 assert.equal(result.collectableMinor,'250');
 assert.deepEqual(result.transfers,[{number:'RIA-TRANSFER',direction:'received',counterparty:'Bob',
  amountMinor:'250',taxMinor:'3',state:'created',createdAt:1}]);
});

test('Postbank funds Rihla reservations, cancellation, and recipient collection without a private wallet',async()=>{
 const bank=new BankFixture();
 try{
  for(const sql of RIHLA_SCHEMA)bank.sqlite.exec(sql.replace(/,INDEX \w+\([^)]*\)/g,'')
   .replace(/ ENGINE=InnoDB DEFAULT CHARSET=utf8mb4$/,''));
  const sender=await resolve(actor),receiver=await resolve(recipient);
  const fixture=await rihlaPostbankFixture(bank,[sender,receiver]);
  await fixture.fund(sender,1000);
  const handle=createGameRihlaAPI(null,bank,settings,{resolve,postbank:fixture.postbank});
  const terms={uuid:actor,recipientUuid:recipient,amount:'9.00'};
  const quote=await (await handle(request({action:'quote',...terms}))).json();
  const send={action:'create',...terms,quoteReference:quote.quoteReference,
   requestId:'00000000-0000-0000-0000-000000000010'};
  assert.equal((await handle(request(send))).status,503);
  await fixture.addAccount('sys_rihla_test');
  await fixture.addAccount('sys_tax_treasury');
  assert.equal((await handle(request({...send,amount:'9.01'}))).status,409);
  const second={...send,requestId:'00000000-0000-0000-0000-000000000011'};
  const competing=await Promise.all([handle(request(send)),handle(request(second))]);
  assert.deepEqual(competing.map(result=>result.status).sort(),[201,503]);
  assert.equal((await fixture.account(sender)).reserved_minor,909);
  const first=await competing.find(result=>result.status===201).json();
  assert.equal((await handle(request({action:'cancel',uuid:recipient,number:first.number}))).status,404);
  const cancellation={action:'cancel',uuid:actor,number:first.number};
  assert.equal((await (await handle(request(cancellation))).json()).state,'cancelled');
  assert.equal((await (await handle(request(cancellation))).json()).state,'cancelled');
  assert.equal((await fixture.account(sender)).reserved_minor,0);
  assert.equal((await fixture.account(sender)).balance_minor,1000);

  const third={...send,requestId:'00000000-0000-0000-0000-000000000012'};
  const posted=await (await handle(request(third))).json();
  assert.deepEqual(await (await handle(request(third))).json(),posted);
  const collect={action:'collect',uuid:recipient,number:posted.number};
  assert.equal((await handle(request({...collect,uuid:actor}))).status,404);
  bank.sqlite.exec(`CREATE TRIGGER fail_credit BEFORE UPDATE OF balance_minor ON pb_accounts
   WHEN NEW.system_key='sys_tax_treasury' BEGIN SELECT RAISE(ABORT,'failed fee'); END`);
  assert.equal((await handle(request(collect))).status,503);
  assert.equal((await fixture.account(sender)).balance_minor,1000);
  assert.equal((await fixture.account(sender)).reserved_minor,909);
  assert.equal((await fixture.account(receiver)).balance_minor,0);
  bank.sqlite.exec('DROP TRIGGER fail_credit');
  const collections=await Promise.all([handle(request(collect)),handle(request(collect))]);
  for(const result of collections)assert.equal((await result.json()).state,'paid');
  assert.equal((await fixture.account(sender)).balance_minor,91);
  assert.equal((await fixture.account(sender)).reserved_minor,0);
  assert.equal((await fixture.account(receiver)).balance_minor,900);
  assert.equal((await bank.first("SELECT balance_minor FROM pb_accounts WHERE system_key='sys_tax_treasury'")).balance_minor,9);
  assert.equal((await bank.first("SELECT balance_minor FROM pb_accounts WHERE system_key='sys_rihla_test'")).balance_minor,0);
  assert.equal((await bank.first('SELECT SUM(amount_minor) AS total FROM pb_entries')).total,0);
  assert.equal((await bank.first('SELECT SUM(balance_minor+reserved_minor) AS total FROM ria_accounts')).total,0);
  const memos=await bank.query('SELECT memo FROM pb_orders');
  assert(memos.every(row=>!row.memo.includes('Alice')&&!row.memo.includes('Bob')&&!row.memo.includes(posted.number)));
  const direct=await bank.first(`SELECT COUNT(*) AS total FROM pb_orders o
   JOIN pb_accounts source ON source.id=o.source_id JOIN pb_accounts target ON target.id=o.target_id
   WHERE o.mode='rihla' AND source.system_key IS NULL AND target.system_key IS NULL`);
  assert.equal(direct.total,0);
 }finally{bank.close();}
});
