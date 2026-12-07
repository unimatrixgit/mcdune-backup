import {validExchangeSort,validExchangeCategory} from '../control-panel/public/exchange-order.mjs';
import {kitsetCatalogue} from './kitset-catalogue.mjs';
import {gameAuthorized,validUuid,json} from './game-link.mjs';
import {can} from './permissions.mjs';
import {createPostbankAuthority} from './postbank-authority.mjs';
import {createExchangeIncentives,verifyExchangeIncentive} from './exchange-incentive.mjs';
import {createGameExchangeService} from './game-exchange-service.mjs';
import {BankError} from './postbank-service.mjs';
import {createBankTradePolicy} from './world-trade-governance.mjs';
import {createCMSItemResolver} from './cms-item-publication.mjs';

const exact=(v,keys)=>v&&typeof v==='object'&&!Array.isArray(v)&&Object.keys(v).length===keys.length&&keys.every(k=>Object.hasOwn(v,k));
const price=v=>Number.isSafeInteger(v)&&v>=1&&v<=100000000;
const amount=v=>Number.isInteger(v)&&v>=1&&v<=64;
export function createGameExchangeAPI(db,bank,pool,settings={},dependencies={}){
 const allowed=dependencies.allowed||(actor=>can(db,actor,'web.menu.inventory'));
 const actorFor=dependencies.actorFor||(async player=>{
  const rows=await db.query("SELECT a.id,a.username,a.role FROM site_accounts a JOIN site_game_links l ON l.user_id=a.id WHERE LOWER(l.minecraft_uuid)=? AND a.password_hash NOT LIKE '!%' AND a.role NOT IN ('system_account','official_account','memorial')",[player]);return rows.length===1?rows[0]:null;
 });
 let service=dependencies.service,storage=null;
 const ensureStorage=async()=>{
  if(dependencies.service)return;
  if(!storage)storage=(async()=>{
   const url=new URL(settings.DUNE_INVENTORY_DATABASE_URL||'');
   if(!bank||url.protocol!=='mysql:'||pool?.dialect!=='mysql')throw Error('Shared MySQL storage required');
   const sql='SELECT @@hostname AS host,@@port AS port,@@server_id AS server_id';
   const [b,g]=await Promise.all([bank.first(sql),pool.query(sql)]),game=g.rows[0];
   if(!game||b.host!==game.host||String(b.port)!==String(game.port)||String(b.server_id)!==String(game.server_id))throw Error('Bank and inventory must share the transaction server');
   const tables=['dune_exchange_listings','dune_exchange_sales','dune_exchange_deliveries'];
   const engines=await bank.query('SELECT TABLE_NAME AS name,ENGINE AS engine FROM information_schema.TABLES WHERE TABLE_SCHEMA=? AND TABLE_NAME IN (?,?,?)',[url.pathname.slice(1),...tables]);
   if(engines.length!==tables.length||engines.some(row=>row.engine!=='InnoDB'||!tables.includes(row.name)))throw Error('Transactional Exchange tables required');
   let publications;
   const resolvePublication=async(tx,row)=>{
    if(row.category!=='cms.item')return null;
    if(!publications){const central=(await db.query('SELECT DATABASE() AS name,@@hostname AS host,@@port AS port,@@server_id AS server_id'))[0];if(!central||['host','port','server_id'].some(k=>String(central[k])!==String(b[k])))throw new BankError('Official publication storage requires review.',503);publications=createCMSItemResolver({centralSchema:central.name,secret:settings.GAME_LINK_SECRET});}
    return publications(tx,row);
   };
   service=createGameExchangeService(bank,{gameSchema:url.pathname.slice(1),resolvePublication,tradePolicy:db.worldTradeEnabled?createBankTradePolicy(db,bank):undefined,incentives:db.exchangeIncentiveEnabled?createExchangeIncentives(bank,{verify:(pool,now)=>verifyExchangeIncentive(db,pool,now)}):null,authority:createPostbankAuthority(db,{bank}),resolveSeller:actorFor,revalidate:async(actor,player)=>{const fresh=await actorFor(player);return fresh?.id===actor.id&&await allowed(fresh)?fresh:null;}});
  })().catch(error=>{storage=null;throw error;});
  await storage;
 };
 const handler=async request=>{
  if(!gameAuthorized(request,settings))return json({message:'Unauthorized'},401);
  const url=new URL(request.url);
  if(request.method!=='POST'||url.pathname!=='/internal/game/exchange'||url.search)return json({message:'Exchange route unavailable.'},404);
  if(!/^application\/json(?:;|$)/i.test(request.headers.get('content-type')||''))return json({message:'JSON required.'},415);
  const reader=request.body?.getReader();if(!reader)return json({message:'Exchange action required.'},400);
  let input;try{let bytes=0;const chunks=[];while(true){const{done,value}=await reader.read();if(done)break;bytes+=value.byteLength;if(bytes>4096){await reader.cancel();return json({message:'Exchange request too large.'},413);}chunks.push(value);}input=JSON.parse(Buffer.concat(chunks).toString('utf8'));}catch{return json({message:'Invalid Exchange request.'},400);}finally{reader.releaseLock();}
  const fields={read_kits:['action','uuid','page'],buy_kit:['action','uuid','requestId','kitsetId','listingVersion','priceMinor','confirmed'],read:['action','uuid','mine','page',...(Object.hasOwn(input||{},'sort')?['sort']:[]),...(Object.hasOwn(input||{},'category')?['category']:[])],prepare_sale:['action','uuid','requestId','amount','priceMinor'],prepare_cancel:['action','uuid','requestId'],buy:['action','uuid','requestId','listingId','amount','priceMinor','confirmed'],buy_resell:['action','uuid','requestId','listingId','amount','priceMinor','resalePriceMinor','confirmed'],pending:['action','uuid']}[input?.action];
  if(input?.action==='read_kits'&&(!Number.isInteger(input.page)||input.page<0||input.page>99)||input?.action==='buy_kit'&&(!validUuid(input.kitsetId)||!price(input.priceMinor)||!Number.isSafeInteger(input.listingVersion)||input.listingVersion<1||input.confirmed!==true))return json({message:'Review the selected kit and price.'},400);
  if(!fields||!exact(input,fields)||!validUuid(input.uuid)||fields.includes('requestId')&&!validUuid(input.requestId)||input.action==='read'&&((Object.hasOwn(input||{},'sort')&&!validExchangeSort(input.sort))||(Object.hasOwn(input||{},'category')&&!validExchangeCategory(input.category))||typeof input.mine!=='boolean'||!Number.isInteger(input.page)||input.page<0||input.page>9999)||['buy','buy_resell','prepare_sale'].includes(input.action)&&(!amount(input.amount)||!price(input.priceMinor))||['buy','buy_resell'].includes(input.action)&&(!/^[1-9]\d{0,17}$/.test(input.listingId)||input.confirmed!==true)||input.action==='buy_resell'&&(!price(input.resalePriceMinor)||input.resalePriceMinor<=input.priceMinor))return json({message:'Review the selected item, quantity and price.'},400);
  try{
   const actor=await actorFor(input.uuid);if(!actor||input.action!=='pending'&&!await allowed(actor))return json({message:'A linked personal account with Exchange access is required.'},403);
   // Paid native delivery receipts remain owed even if new purchases are disabled.
   if(input.action!=='pending'){const paused=await db.prepare("SELECT setting_value FROM website_settings WHERE setting_key='exchange_public_enabled'").first();if(paused?.setting_value==='false')return json({message:'The Exchange is temporarily paused.'},503);}
   if(['read_kits','buy_kit'].includes(input.action)){if(!dependencies.kitsetCommerce)return json({message:'Kit purchasing is temporarily unavailable.'},503);let result;if(input.action==='buy_kit')result=await dependencies.kitsetCommerce.buy(actor,input.uuid,input);else{const rows=await kitsetCatalogue(db,{commerce:dependencies.kitsetCommerce}),start=input.page*12;result={page:input.page,hasNext:rows.length>start+12,listings:rows.slice(start,start+12).map(row=>({kitsetId:row.listingId,listingVersion:row.listingVersion,title:row.name,seller:row.ownerName,priceMinor:row.priceCents,items:row.kitset.items.reduce((n,i)=>n+i.quantity,0),purchaseAvailable:row.purchaseAvailable}))};}return json({ok:true,schema:1,action:input.action,playerUuid:input.uuid,...result});}
   await ensureStorage();let result;
   if(input.action==='read')result=await service.list(actor,input.uuid,input);
   else if(['buy','buy_resell'].includes(input.action))result=await service.buy(actor,input.uuid,input);
   else if(input.action==='pending')result=await service.pending(actor,input.uuid);
   else if(input.action==='prepare_sale'){result=await service.prepareSale(actor);Object.assign(result,{requestId:input.requestId,amount:input.amount,priceMinor:input.priceMinor,expiresAt:Date.now()+30000});}
   else result={allowed:true,requestId:input.requestId,expiresAt:Date.now()+30000};
   return json({ok:true,schema:1,action:input.action,playerUuid:input.uuid,...result});
  }catch(error){if(!(error instanceof BankError)){const safe=value=>typeof value==='string'&&/^[A-Za-z0-9_]{1,64}$/.test(value)?value:'unknown';(dependencies.reportError||((details)=>console.error('Game Exchange failure',JSON.stringify(details))))({action:input.action,requestId:validUuid(input.requestId)?input.requestId:null,code:safe(error.code),name:safe(error.name)});}return json({message:error instanceof BankError?error.message:'The Exchange is temporarily unavailable. Retry the same purchase reference; paid items remain queued.'},error instanceof BankError?error.status||409:503);}
 };
 return Object.assign(handler,{async purchaseFor(user,input){
  const link=await db.prepare('SELECT minecraft_uuid FROM site_game_links WHERE user_id=?').bind(user.id).first();
  if(!validUuid(link?.minecraft_uuid))throw new BankError('Link your Minecraft account first.',403);
  const actor=await actorFor(link.minecraft_uuid.toLowerCase());
  if(!actor||actor.id!==user.id||!await allowed(actor))throw new BankError('Your current Exchange authority is unavailable.',403);
  const paused=await db.prepare("SELECT setting_value FROM website_settings WHERE setting_key='exchange_public_enabled'").first();if(paused?.setting_value==='false')throw new BankError('The Exchange is temporarily paused.',503);
  await ensureStorage();return service.buy(actor,link.minecraft_uuid.toLowerCase(),input);
 }});
}
