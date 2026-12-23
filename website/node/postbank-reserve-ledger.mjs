import {readFederalReserve} from './federal-reserve.mjs';
import {money} from './postbank-catalogue.mjs';
// Public transparency covers only the Federal Reserve account's own ledger.
// Counterparty names/numbers are intentionally public; credentials, identities,
// audit metadata and unrelated account activity are never selected.
export function createReserveLedger(db,{clock=Date.now}={}){
 let cached=null,expires=0;const pages=new Map();
 const response=(data,status=200)=>Response.json(data,{status,headers:{'Cache-Control':status===200?'public, max-age=15':'no-store','X-Content-Type-Options':'nosniff'}});
 return async request=>{
  if(request.method!=='GET')return response({message:'Method not allowed.'},405);
  const url=new URL(request.url);if([...url.searchParams.keys()].some(k=>k!=='page')||url.searchParams.getAll('page').length>1)return response({message:'Use only the page filter.'},400);
  const raw=url.searchParams.get('page')||'1';if(!/^[1-9]\d{0,4}$/.test(raw))return response({message:'Select a valid ledger page.'},400);const page=Number(raw);
  if(!db)return response({message:'The reserve ledger is temporarily unavailable.'},503);
  try{
   const now=clock();if(now>=expires){cached=null;pages.clear();expires=now+15000;}
   if(!cached){cached=await db.transaction(async tx=>{const account=await tx.first("SELECT id,account_number,display_name,balance_minor FROM pb_accounts WHERE system_key='sys_bank_capital_issuer'");if(!account)return null;
    const fed=await readFederalReserve(tx),since=fed?.enabled?fed.resetAt:0,epoch=fed?.enabled?fed.epoch:null;
    const total=await tx.first("SELECT COUNT(*) n,COALESCE(MAX(l.id),0) lastId,COALESCE(SUM(CASE WHEN l.amount_minor<0 THEN -l.amount_minor ELSE 0 END),0) issued,COALESCE(SUM(CASE WHEN l.amount_minor>0 THEN l.amount_minor ELSE 0 END),0) returned FROM pb_entries l JOIN pb_orders o ON o.id=l.order_id WHERE l.account_id=? AND l.created_at>=? AND o.mode<>'reset'",[account.id,since]);return {since,epoch,accountId:account.id,lastId:String(total.lastId),account:{name:account.display_name,number:account.account_number,balance:money(account.balance_minor)},totals:{issued:money(total.issued),returned:money(total.returned),netIssued:money(BigInt(total.issued)-BigInt(total.returned)),transactions:Number(total.n)},asOf:now};});if(!cached)return response({message:'The Federal Reserve account is not available.'},503);}

   const totalPages=Math.max(1,Math.ceil(cached.totals.transactions/25));if(page>totalPages)return response({message:'Ledger page not found.'},404);
   let records=pages.get(page);if(!records){const rows=await db.query("SELECT l.id,l.amount_minor,l.balance_after_minor,o.id payment_id,o.memo,o.mode,o.state,o.created_at,o.posted_at,s.account_number source_number,t.account_number target_number,CASE WHEN o.mode='grant' AND s.system_key='sys_bank_capital_issuer' THEN 'Grand Nagus' ELSE COALESCE(es.display_name,s.display_name) END source_name,COALESCE(et.display_name,t.display_name) target_name FROM pb_entries l JOIN pb_orders o ON o.id=l.order_id JOIN pb_accounts s ON s.id=o.source_id LEFT JOIN pb_clients cs ON cs.client_number=s.client_number LEFT JOIN pb_entities es ON es.id=cs.entity_id JOIN pb_accounts t ON t.id=o.target_id LEFT JOIN pb_clients ct ON ct.client_number=t.client_number LEFT JOIN pb_entities et ON et.id=ct.entity_id WHERE l.account_id=? AND l.id<=? AND l.created_at>=? AND o.mode<>'reset' ORDER BY l.created_at DESC,l.id DESC LIMIT 25 OFFSET "+((page-1)*25),[cached.accountId,cached.lastId,cached.since]);records=rows.map(r=>({paymentId:r.payment_id,reference:r.memo,mode:r.mode,state:r.state,createdAt:Number(r.created_at),postedAt:r.posted_at===null?null:Number(r.posted_at),from:{name:r.source_name,number:r.source_number},to:{name:r.target_name,number:r.target_number},direction:BigInt(r.amount_minor)<0n?'issued':'returned',amount:money(BigInt(r.amount_minor)<0n?-BigInt(r.amount_minor):BigInt(r.amount_minor)),reserveBalanceAfter:money(r.balance_after_minor)}));if(pages.size<50)pages.set(page,records);}
   return response({epoch:cached.epoch,since:cached.since,account:cached.account,totals:cached.totals,records,page,totalPages,hasMore:page<totalPages,asOf:cached.asOf});
  }catch{return response({message:'The public reserve ledger could not be confirmed. Please retry shortly.'},503);}
 };
}
