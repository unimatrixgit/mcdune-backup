import {createHash} from 'node:crypto';
import {gameAuthorized,validUuid,json} from './game-link.mjs';
import {postPayrollIssue} from './postbank-payroll-issuer.mjs';
import {ordinaryPaymentAccount} from './postbank-recipient-policy.mjs';
import {SPICE_POLICY,spiceQuote} from './spice-policy.mjs';
import {federalSpicePolicy} from './federal-reserve.mjs';
export {SPICE_POLICY,spiceQuote} from './spice-policy.mjs';

// Preserve the existing 15 DM commodity price and sanctioned Guild +33%.
// A quote is not payment: only Core's committed inventory receipt earns DM.
export const spiceFingerprint=(uuid,channel,amount)=>createHash('sha256').update(`spice-sale-v1\n${uuid}\n${channel}\n${amount}`).digest('hex');
export const activeSmugglerQuest=journal=>!!journal?.quests?.some(q=>q.state==='active'&&(q.branch==='smugglers'||q.id?.startsWith('RPT-CARGO-')));
const channelForServer=(server,channel)=>server==='kaitain'?channel==='light':server==='arrakis'&&['guild','smuggler'].includes(channel);
const accounts=`SELECT a.*,e.active entity_active,p.state package_state FROM pb_accounts a JOIN pb_clients c ON c.client_number=a.client_number JOIN pb_entities e ON e.id=c.entity_id JOIN pb_packages p ON p.id=a.package_id WHERE e.kind='person' AND e.external_key=? AND a.type_code IN ('102','103','104','108') ORDER BY CASE WHEN a.type_code='102' THEN 0 ELSE 1 END,a.id`;
export async function ensureSpiceSaleStorage(bank){
 await bank.query(`CREATE TABLE IF NOT EXISTS pb_spice_sales (id CHAR(36) PRIMARY KEY,actor_id CHAR(36) NOT NULL,player_uuid CHAR(36) NOT NULL,channel VARCHAR(16) NOT NULL,quantity INT NOT NULL,fingerprint CHAR(64) NOT NULL,created_at BIGINT NOT NULL,expires_at BIGINT NOT NULL,quest_reported_at BIGINT NULL,INDEX(player_uuid,created_at)) ENGINE=InnoDB`);
 const found=await bank.first("SELECT COLUMN_NAME FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='pb_spice_sales' AND COLUMN_NAME='quest_reported_at'");
 if(!found)try{await bank.query('ALTER TABLE pb_spice_sales ADD COLUMN quest_reported_at BIGINT NULL');}catch(e){if(e.code!=='ER_DUP_FIELDNAME'&&e.errno!==1060)throw e;}
 const quote=await bank.first("SELECT COLUMN_NAME FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='pb_spice_sales' AND COLUMN_NAME='quote_json'");
 if(!quote)try{await bank.query('ALTER TABLE pb_spice_sales ADD COLUMN quote_json TEXT NULL');}catch(e){if(e.code!=='ER_DUP_FIELDNAME'&&e.errno!==1060)throw e;}
}
export function createGameSpiceAPI(db,bank,pool,settings,{pol,clock=Date.now,verifyStorage,recordSale}={}){
 let storage,schema;
 const first=(s,q,a=[])=>s.first?s.first(q,a):s.query(q,a).then(rows=>rows[0]);
 async function ready(){if(!storage)storage=(async()=>{
  if(verifyStorage){schema=await verifyStorage();return;}
  const url=new URL(settings.DUNE_INVENTORY_DATABASE_URL||'');schema=url.pathname.slice(1);
  if(!bank||pool?.dialect!=='mysql'||url.protocol!=='mysql:'||!/^[a-z][a-z0-9_]{2,63}$/.test(schema))throw Error('Spice banking unavailable.');
  const q='SELECT @@hostname host,@@port port,@@server_id server_id',b=await bank.first(q),g=(await pool.query(q)).rows[0];
  if(!g||['host','port','server_id'].some(k=>String(b[k])!==String(g[k])))throw Error('Spice banking unavailable.');
  const engine=await bank.first('SELECT ENGINE engine FROM information_schema.TABLES WHERE TABLE_SCHEMA=? AND TABLE_NAME=?',[schema,'dune_exchange_inventory_ops']);
  if(engine?.engine!=='InnoDB')throw Error('Spice inventory checkpoint unavailable.');
  await ensureSpiceSaleStorage(bank);
 })().catch(e=>{storage=null;throw e;});return storage;}
 async function actor(uuid){const rows=await db.query("SELECT a.id,a.username,a.role FROM site_accounts a JOIN site_game_links l ON l.user_id=a.id WHERE LOWER(l.minecraft_uuid)=? AND a.password_hash NOT LIKE '!%' AND a.role NOT IN ('system_account','official_account','memorial')",[uuid]);return rows.length===1?rows[0]:null;}
 async function smuggler(user){if(!pol?.quests)return false;return activeSmugglerQuest(await pol.quests.list({...user,revalidate:async()=>user}));}
 async function recipient(store,user){return (await store.query(accounts,[user.id])).find(ordinaryPaymentAccount);}
 return async request=>{
  if(!gameAuthorized(request,settings))return json({message:'Unauthorized'},401);
  const url=new URL(request.url);if(request.method!=='POST'||url.pathname!=='/internal/game/spice'||url.search)return json({message:'Spice route unavailable.'},404);
  if(!/^application\/json(?:;|$)/i.test(request.headers.get('content-type')||''))return json({message:'JSON required.'},415);
  let input;try{const reader=request.body?.getReader();if(!reader)throw Error();let size=0,parts=[];try{for(;;){const {done,value}=await reader.read();if(done)break;size+=value.byteLength;if(size>2048){await reader.cancel();throw Error();}parts.push(value);}}finally{reader.releaseLock();}input=JSON.parse(Buffer.concat(parts).toString());}catch{return json({message:'Invalid spice request.'},400);}
  const fields={read:['action','uuid','server'],pending:['action','uuid','server'],prepare:['action','uuid','server','requestId','channel','amount','confirmed'],settle:['action','uuid','server','requestId']}[input?.action];
  if(!fields||Object.keys(input).length!==fields.length||!fields.every(k=>Object.hasOwn(input,k))||!validUuid(input.uuid)||!['arrakis','kaitain'].includes(input.server)||!['read','pending'].includes(input.action)&&!validUuid(input.requestId))return json({message:'Spice sales are available on Arrakis or Salusa Secundus only.'},400);
  try{
   await ready();const user=await actor(input.uuid);if(!user)return json({message:'Link your personal account first.'},403);
   if(input.action==='read')return json({ok:true,playerUuid:input.uuid,policy:await federalSpicePolicy(bank),smugglerEnabled:input.server==='arrakis'&&await smuggler(user),lightEnabled:input.server==='kaitain',hasAccount:!!await recipient(bank,user)});
   if(input.action==='pending'){const channels=input.server==='kaitain'?"s.channel='light'":"s.channel IN ('guild','smuggler')";const rows=await bank.query('SELECT s.id FROM pb_spice_sales s JOIN `'+schema+'`.dune_exchange_inventory_ops r ON r.id=s.id LEFT JOIN pb_orders o ON o.id=s.id WHERE s.player_uuid=? AND s.actor_id=? AND '+channels+' AND (o.id IS NULL'+(recordSale?' OR s.quest_reported_at IS NULL':'')+') ORDER BY s.created_at LIMIT 16',[input.uuid,user.id]);return json({ok:true,pending:rows.map(r=>r.id)});}
   if(input.action==='prepare'){
    if(input.confirmed!==true)throw Error('Confirm the sale first.');if(!channelForServer(input.server,input.channel))return json({message:'Choose the matching spice buyer for this world.'},400);const quote=spiceQuote(input.channel,input.amount,await federalSpicePolicy(bank));
    if(input.channel==='smuggler'&&!await smuggler(user))return json({message:'Start a Smuggler quest before selling to Esmar Tuek.'},403);
    if(!await recipient(bank,user))throw Error('An active personal bank account is required.');
    const fingerprint=spiceFingerprint(input.uuid,input.channel,input.amount),now=clock();
    const row=await bank.transaction(async tx=>{const prior=await tx.first('SELECT * FROM pb_spice_sales WHERE id=? FOR UPDATE',[input.requestId]);if(prior){if(prior.actor_id!==user.id||prior.player_uuid!==input.uuid||prior.fingerprint!==fingerprint)throw Error('Sale reference conflict.');return prior;}await tx.query('INSERT INTO pb_spice_sales(id,actor_id,player_uuid,channel,quantity,fingerprint,created_at,expires_at,quote_json) VALUES(?,?,?,?,?,?,?,?,?)',[input.requestId,user.id,input.uuid,input.channel,input.amount,fingerprint,now,now+30000,JSON.stringify(quote)]);return {expires_at:now+30000,quote_json:JSON.stringify(quote)};});
    return json({ok:true,allowed:true,action:'prepare_spice',playerUuid:input.uuid,requestId:input.requestId,fingerprint,expiresAt:Number(row.expires_at),...(row.quote_json?JSON.parse(row.quote_json):spiceQuote(input.channel,input.amount))});
   }
   const paid=await bank.transaction(async tx=>{
    const sale=await tx.first('SELECT * FROM pb_spice_sales WHERE id=? FOR UPDATE',[input.requestId]);if(!sale||sale.actor_id!==user.id||sale.player_uuid!==input.uuid||!channelForServer(input.server,sale.channel))throw Error('Spice receipt unavailable.');
    const quote=sale.quote_json?JSON.parse(sale.quote_json):spiceQuote(sale.channel,Number(sale.quantity));
    // Native receipts are append-only; the sale and bank-order locks serialize payment.
    // Do not require write/locking privileges on the game's inventory evidence.
    const receipt=await tx.first('SELECT id,actor_uuid,kind,fingerprint,listing_id,created_at FROM `'+schema+'`.dune_exchange_inventory_ops WHERE id=?',[sale.id]);
    if(!receipt||receipt.actor_uuid!==input.uuid||receipt.kind!=='spice-'+sale.channel||Number(receipt.listing_id)!==quote.amount||receipt.fingerprint!==sale.fingerprint||Number(receipt.created_at)<Number(sale.created_at)-5000||Number(receipt.created_at)>Number(sale.expires_at))throw Error('Spice has not been surrendered to the inventory checkpoint.');
    const previous=await tx.first('SELECT * FROM pb_orders WHERE id=? FOR UPDATE',[sale.id]);
    if(previous){if(previous.state!=='posted'||previous.actor_id!==user.id||previous.fingerprint!==sale.fingerprint||BigInt(previous.amount_minor)!==BigInt(quote.netMinor))throw Error('Spice payment requires review.');return {ok:true,replayed:true,...quote};}
    // Lock all three accounts in stable order before any double-entry posting.
    const target=await recipient(tx,user);if(!target)throw Error('Your bank account is unavailable. Spice payment remains owed.');
    const rows=await tx.query("SELECT * FROM pb_accounts WHERE system_key IN ('sys_payroll_po','sys_tax_treasury') OR id=? ORDER BY id FOR UPDATE",[target.id]);
    const po=rows.find(a=>a.system_key==='sys_payroll_po'),tax=rows.find(a=>a.system_key==='sys_tax_treasury'),destination=rows.find(a=>String(a.id)===String(target.id));
    if(!po||!tax||!destination)throw Error('P&O payout accounts unavailable.');
    const post=async(id,to,amount,fingerprint,memo)=>{await tx.query("INSERT INTO pb_orders(id,actor_id,source_id,target_id,fingerprint,amount_minor,memo,mode,state,created_at) VALUES(?,?,?,?,?,?,?,'spice','queued',?)",[id,user.id,po.id,to.id,fingerprint,String(amount),memo,clock()]);await postPayrollIssue(tx,{id,actor_id:user.id,amount_minor:String(amount)},po,to,{now:clock()});po.balance_minor=String(BigInt(po.balance_minor)-BigInt(amount));};
    await post(sale.id,destination,quote.netMinor,sale.fingerprint,'Spice sale · '+sale.channel+' · '+quote.amount);
    if(quote.taxMinor){const h=createHash('sha256').update('spice-tax:'+sale.id).digest('hex'),id=h.slice(0,8)+'-'+h.slice(8,12)+'-5'+h.slice(13,16)+'-a'+h.slice(17,20)+'-'+h.slice(20,32);await post(id,tax,quote.taxMinor,sale.fingerprint,'Spice sale · Trust levy');}
    return {ok:true,replayed:false,...quote};
   });
   if(recordSale){
    const reported=await bank.first('SELECT quest_reported_at FROM pb_spice_sales WHERE id=?',[input.requestId]);
    if(reported?.quest_reported_at==null)try{
     if(paid.channel!=='light')await recordSale(user,{requestId:input.requestId,uuid:input.uuid});
     await bank.query('UPDATE pb_spice_sales SET quest_reported_at=? WHERE id=? AND actor_id=? AND player_uuid=? AND quest_reported_at IS NULL',[clock(),input.requestId,user.id,input.uuid]);
    }catch{return json({...paid,questProgressPending:true});}
   }
   return json(paid);
  }catch(error){return json({message:/^(Choose|Confirm|Start|An active|Your bank|Spice |Sale reference|P&O)/.test(error.message||'')?error.message:'Spice banking is temporarily unavailable. Committed sales remain payable.'},409);}
 };
}
