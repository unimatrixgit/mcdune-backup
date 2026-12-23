import {createHash} from 'node:crypto';
import {identity} from './auth.mjs';
import {gameAuthorized,json,validUuid} from './game-link.mjs';
import {money,transferAmount} from './postbank-catalogue.mjs';
export const RIHLA_SCHEMA=[
 `CREATE TABLE IF NOT EXISTS ria_accounts(owner_id CHAR(36) PRIMARY KEY,account_number VARCHAR(40) NOT NULL UNIQUE,balance_minor BIGINT NOT NULL DEFAULT 0,reserved_minor BIGINT NOT NULL DEFAULT 0,created_at BIGINT NOT NULL) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4`,
 `CREATE TABLE IF NOT EXISTS ria_transfers(id CHAR(36) PRIMARY KEY,transaction_number VARCHAR(40) NOT NULL UNIQUE,sender_id CHAR(36) NOT NULL,recipient_id CHAR(36) NOT NULL,sender_name VARCHAR(100) NOT NULL,recipient_name VARCHAR(100) NOT NULL,amount_minor BIGINT NOT NULL,tax_minor BIGINT NOT NULL,state VARCHAR(16) NOT NULL,jarvis_instance_id CHAR(36) NOT NULL UNIQUE,created_at BIGINT NOT NULL,INDEX ria_sender_history(sender_id,created_at,id),INDEX ria_recipient_history(recipient_id,created_at,id)) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4`
];
// Use the existing private financial store and transaction wrapper. Rihla is not
// a Postbank package/account: normal account, staff and statement queries cannot include it.
export const RIHLA_INSTRUMENT=Object.freeze({id:'rihla-transfer',prefix:'RIA',currency:'DM',use:'ingame-only',states:['created','paid','cancelled'],taxRecipient:'sys_tax_treasury',ownerVisible:true,staffVisible:false});
const uuid=id=>typeof id==='string'&&/^[a-f0-9]{8}(?:-[a-f0-9]{4}){3}-[a-f0-9]{12}$/i.test(id);
export const rihlaAccountNumber=id=>'RIA-'+createHash('sha256').update('rihla:account:'+id).digest('hex').slice(0,24).toUpperCase();
export function rihlaQuote(value){const amount=transferAmount(value),rate=amount>300000n?5n:1n,tax=(amount*rate+99n)/100n,total=amount+tax;if(total>9223372036854775807n)throw Error('Amount and tax exceed the ledger limit.');return{amountMinor:String(amount),taxMinor:String(tax),totalMinor:String(total),ratePercent:Number(rate),recipient:RIHLA_INSTRUMENT.taxRecipient};}
export async function ensureRihlaAccount(bank,ownerId,{clock=Date.now}={}){if(!uuid(ownerId))throw Error('Account identity required');await bank.query('INSERT INTO ria_accounts(owner_id,account_number,balance_minor,reserved_minor,created_at) VALUES(?,?,0,0,?) ON DUPLICATE KEY UPDATE owner_id=VALUES(owner_id)',[ownerId,rihlaAccountNumber(ownerId),clock()]);}
export async function provisionRihlaAccounts(central,bank,{clock=Date.now}={}){if(!bank)return{state:'unavailable',accounts:0};let cursor='',accounts=0;while(true){const rows=await central.query('SELECT id FROM site_accounts WHERE id>? ORDER BY id LIMIT 200',[cursor]);if(!rows.length)break;await bank.transaction(async tx=>{for(const row of rows)await ensureRihlaAccount(tx,row.id,{clock});});accounts+=rows.length;cursor=rows.at(-1).id;}return{state:'ready',accounts};}
export function createRihlaAPI(central,bank,{authenticate=r=>identity(r,central),clock=Date.now}={}){return async request=>{const reply=(data,status=200)=>Response.json(data,{status,headers:{'Cache-Control':'private, no-store',Vary:'Cookie','X-Content-Type-Options':'nosniff'}});try{
 const user=await authenticate(request);if(!user)return reply({message:'Sign in to view Rihla.'},401);
 if(request.method!=='GET')return reply({message:'Rihla on the website is read-only. Use the in-game service.'},405);
 const url=new URL(request.url);if([...url.searchParams.keys()].some(k=>k!=='page')||url.searchParams.getAll('page').length>1)return reply({message:'Account overrides are not accepted.'},400);const raw=url.searchParams.get('page')||'1';if(!/^[1-9]\d{0,5}$/.test(raw))return reply({message:'Invalid page.'},400);const page=Number(raw);if(page>10000)return reply({message:'Invalid page.'},400);
 if(!bank)return reply({message:'Rihla records are temporarily unavailable.'},503);
 await ensureRihlaAccount(bank,user.id,{clock});const account=await bank.first('SELECT account_number FROM ria_accounts WHERE owner_id=?',[user.id]);const rows=await bank.query('SELECT transaction_number,sender_name,recipient_name,amount_minor,state FROM ria_transfers WHERE sender_id=? OR recipient_id=? ORDER BY created_at DESC,id DESC LIMIT 26 OFFSET '+((page-1)*25),[user.id,user.id]);
 return reply({account:{number:account.account_number,currency:'DM'},page,hasMore:rows.length>25,transactions:rows.slice(0,25).map(r=>({number:r.transaction_number,sender:r.sender_name,recipient:r.recipient_name,amount:money(r.amount_minor),status:r.state}))});
 }catch{return reply({message:'Rihla records are temporarily unavailable.'},503);}};}

export function createGameRihlaAPI(central,bank,settings={},deps={}){
 const clock=deps.clock??Date.now;
 const postbank=deps.postbank;
 const quoteReference=(actor,recipient,quote)=>createHash('sha256')
  .update(JSON.stringify([actor.id,recipient.id,quote.amountMinor,quote.taxMinor])).digest('hex');
 const transferView=row=>({ok:true,number:row.transaction_number,state:row.state,
  amountMinor:String(row.amount_minor),taxMinor:String(row.tax_minor)});
 const resolve=deps.resolve??(async uuid=>{
  const rows=await central.query(`SELECT a.id,a.username,a.role FROM site_accounts a
    JOIN site_game_links l ON l.user_id=a.id
    WHERE LOWER(l.minecraft_uuid)=? AND a.password_hash NOT LIKE '!%'
      AND a.role NOT IN ('system_account','official_account','memorial')`,[uuid]);
  return rows.length===1?rows[0]:null;
 });
 async function collect(actor,number){
  return bank.transaction(async tx=>{
   const row=await tx.first('SELECT * FROM ria_transfers WHERE transaction_number=? AND recipient_id=? FOR UPDATE',
    [number,actor.id]);
   if(!row)return null;
   if(row.state!=='created')return transferView(row);
   const amount=BigInt(row.amount_minor),fee=BigInt(row.tax_minor);
   if(amount<=0n||fee<=0n||row.sender_id===actor.id)throw Error('Invalid Rihla transfer.');
   const fingerprint=quoteReference({id:row.sender_id},actor,{amountMinor:String(amount),taxMinor:String(fee)});
   await postbank.settle(tx,{actor:{id:row.sender_id},requestId:row.id,purpose:'transfer',amount:amount+fee,fingerprint,aborted:false});
   await postbank.payFromBacking(tx,{actor,requestId:row.id,purpose:'transfer',amount,fee,fingerprint});
   await tx.query("UPDATE ria_transfers SET state='paid' WHERE id=?",[row.id]);
   return transferView({...row,state:'paid'});
  });
 }
 return async request=>{
  if(request.method!=='POST')return json({message:'Method not allowed.'},405);
  if(!gameAuthorized(request,settings))return json({message:'Unauthorized.'},401);
  let input;
  try{
   const body=await request.text();
   if(body.length>4096)return json({message:'Rihla request is too large.'},413);
   input=JSON.parse(body);
  }catch{return json({message:'Invalid Rihla request.'},400);}
  if(!input||!validUuid(input.uuid))return json({message:'Invalid Rihla request.'},400);
  const fields={
   read:['action','uuid'],quote:['action','uuid','amount','recipientUuid'],
   create:['action','uuid','amount','recipientUuid','quoteReference','requestId'],
   cancel:['action','uuid','number'],collect:['action','uuid','number'],collectAll:['action','uuid'],
   cash_prepare:['action','uuid','server','requestId','direction','pieces'],cash_pending:['action','uuid','server'],
   cash_settle:['action','uuid','server','requestId'],cash_prepare_abort:['action','uuid','server','requestId'],cash_lookup:['action','uuid','voucher'],cash_recent_deposit:['action','uuid'],
   cash_redeem_bank:['action','uuid','server','requestId','voucher'],
   cash_redeem_cash:['action','uuid','server','requestId','voucher','direction','pieces']
  };
  if(!Object.hasOwn(fields,input.action)||Object.keys(input).some(key=>!fields[input.action].includes(key)))
   return json({message:'Invalid Rihla request.'},400);
  try{
   const actor=await resolve(input.uuid);
   if(!actor)return json({message:'Link your active personal website account first.'},403);
   if(!bank)return json({message:'Rihla records are temporarily unavailable.'},503);
   if(input.action.startsWith('cash_')){
    if(typeof deps.cashLedger!=='function')return json({message:'Rihla cash custody is unavailable.'},503);
    return json(await deps.cashLedger(actor,input));
   }
   if(['create','cancel','collect','collectAll'].includes(input.action)&&!postbank)
    return json({message:'Rihla transfer settlement is unavailable.'},503);
   if(input.action==='quote'||input.action==='create'){
    if(!validUuid(input.recipientUuid)||input.recipientUuid===input.uuid)
     return json({message:'Choose another linked player.'},400);
    let quote;
    try{quote=rihlaQuote(input.amount);}catch(error){return json({message:error.message},400);}
    const recipient=await resolve(input.recipientUuid);
    if(!recipient||recipient.id===actor.id)return json({message:'Choose another linked player.'},400);
    const reference=quoteReference(actor,recipient,quote);
    if(input.action==='quote')return json({ok:true,...quote,recipientName:recipient.username,quoteReference:reference});
    if(!validUuid(input.requestId)||input.quoteReference!==reference)
     return json({message:'The Rihla quote changed. Request a fresh quote.'},409);
    return await bank.transaction(async tx=>{
     await ensureRihlaAccount(tx,actor.id,{clock});
     const prior=await tx.first('SELECT * FROM ria_transfers WHERE jarvis_instance_id=? FOR UPDATE',[input.requestId]);
     if(prior){
      if(prior.sender_id!==actor.id||prior.recipient_id!==recipient.id||
        String(prior.amount_minor)!==quote.amountMinor||String(prior.tax_minor)!==quote.taxMinor)
       return json({message:'This Rihla request reference was already used.'},409);
      return json(transferView(prior));
     }
     await postbank.reserve(tx,{actor,requestId:input.requestId,purpose:'transfer',amount:BigInt(quote.totalMinor),fingerprint:reference});
     const number='RIA-'+input.requestId.replaceAll('-','').toUpperCase();
     await tx.query(`INSERT INTO ria_transfers(id,transaction_number,sender_id,recipient_id,sender_name,recipient_name,
      amount_minor,tax_minor,state,jarvis_instance_id,created_at) VALUES(?,?,?,?,?,?,?,?,'created',?,?)`,
      [input.requestId,number,actor.id,recipient.id,actor.username,recipient.username,
       quote.amountMinor,quote.taxMinor,input.requestId,clock()]);
     return json({ok:true,number,state:'created',amountMinor:quote.amountMinor,taxMinor:quote.taxMinor},201);
    });
   }
   if(input.action==='collect'||input.action==='collectAll'){
    if(input.action==='collect'){
     if(typeof input.number!=='string'||!/^RIA-[A-Z0-9-]{1,36}$/.test(input.number))
      return json({message:'Invalid RIA reference.'},400);
     const result=await collect(actor,input.number);
     if(!result)return json({message:'Transfer unavailable.'},404);
     if(result.state!=='paid')return json({message:'This transfer cannot be collected.'},409);
     return json(result);
    }
    const rows=await bank.query("SELECT transaction_number FROM ria_transfers WHERE recipient_id=? AND state='created' ORDER BY created_at,id LIMIT 26",[actor.id]);
    let collected=0,failed=0;
    for(const row of rows.slice(0,25)){
     try{if((await collect(actor,row.transaction_number))?.state==='paid')collected++;}
     catch{failed++;}
    }
    return json({ok:true,collected,failed,hasMore:rows.length>25});
   }
   if(input.action==='cancel'){
    if(typeof input.number!=='string'||!/^RIA-[A-Z0-9-]{1,36}$/.test(input.number))
     return json({message:'Invalid RIA reference.'},400);
    return await bank.transaction(async tx=>{
     const row=await tx.first('SELECT * FROM ria_transfers WHERE transaction_number=? AND sender_id=? FOR UPDATE',
      [input.number,actor.id]);
     if(!row)return json({message:'Transfer unavailable.'},404);
     if(row.state==='cancelled')return json(transferView(row));
     if(row.state!=='created')return json({message:'This transfer cannot be cancelled.'},409);
     const amount=BigInt(row.amount_minor)+BigInt(row.tax_minor);
     const fingerprint=quoteReference(actor,{id:row.recipient_id},{amountMinor:String(row.amount_minor),taxMinor:String(row.tax_minor)});
     await postbank.settle(tx,{actor,requestId:row.id,purpose:'transfer',amount,fingerprint,aborted:true});
     await tx.query("UPDATE ria_transfers SET state='cancelled' WHERE id=?",[row.id]);
     return json(transferView({...row,state:'cancelled'}));
    });
   }
   const availableMinor=postbank?await postbank.balance(actor):null;
   return json(await bank.transaction(async tx=>{
    await ensureRihlaAccount(tx,actor.id,{clock});
    const account=await tx.first('SELECT account_number FROM ria_accounts WHERE owner_id=?',[actor.id]);
    const rows=await tx.query(`SELECT transaction_number,sender_id,sender_name,recipient_name,amount_minor,tax_minor,state,created_at
      FROM ria_transfers WHERE sender_id=? OR recipient_id=? ORDER BY created_at DESC,id DESC LIMIT 25`,[actor.id,actor.id]);
    const pending=await tx.first("SELECT COALESCE(SUM(amount_minor),0) AS total_minor FROM ria_transfers WHERE recipient_id=? AND state='created'",[actor.id]);
    const sentPending=await tx.first("SELECT COALESCE(SUM(amount_minor+tax_minor),0) AS total_minor FROM ria_transfers WHERE sender_id=? AND state='created'",[actor.id]);
    return {ok:true,accountNo:account.account_number,availableMinor,reservedMinor:String(sentPending.total_minor),
     collectableMinor:String(pending.total_minor),transfers:rows.map(row=>{
      const sent=row.sender_id===actor.id;
      return {number:row.transaction_number,direction:sent?'sent':'received',
       counterparty:sent?row.recipient_name:row.sender_name,amountMinor:String(row.amount_minor),taxMinor:String(row.tax_minor),
       state:row.state,createdAt:Number(row.created_at)};
     })};
   }));
  }catch{return json({message:'Rihla records are temporarily unavailable.'},503);}
 };
}
