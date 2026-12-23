import {createHash,createHmac,timingSafeEqual} from 'node:crypto';
import {STAFF_OFFICE_ACCOUNT_ID} from './organisation-keys.mjs';
import {hqItemMetadata} from './minecraft-item-payload.mjs';
import {BankError} from './postbank-service.mjs';

export const CMS_ITEM_SCHEMA=`CREATE TABLE IF NOT EXISTS jarvis_item_publications(key_id CHAR(36) PRIMARY KEY,listing_id BIGINT NOT NULL UNIQUE,binding_json TEXT NOT NULL,binding_signature CHAR(64) NOT NULL,published_at BIGINT NOT NULL)`;
const digest=value=>createHash('sha256').update(value).digest('hex');
const schema=value=>{if(!/^[a-z][a-z0-9_]{2,63}$/.test(value||''))throw TypeError('Verified publication schema required');return '`'+value+'`';};
const sign=(secret,raw)=>createHmac('sha256',secret).update('cms.item:'+raw).digest('hex');
const unavailable=()=>new BankError('The official item publication requires review. No payment was taken.',409);
function definition(row,secret){
 if(!hqItemMetadata(row.payload,row.material,secret).nativeMetadata)throw unavailable();
 return JSON.parse(Buffer.from(row.payload.split('.')[1],'base64').toString('utf8'));
}
function checkVersion(key,version,def){
 if(!key||!version||key.account_id!==STAFF_OFFICE_ACCOUNT_ID||key.key_type!=='item-definition'||key.revoked_at!==null||key.expires_at!=null||key.scope_id!==`item:${version.design_id}:v${version.revision}`||def.keyId!==key.id||digest(version.design_json)!==version.fingerprint||JSON.stringify(JSON.parse(version.design_json))!==JSON.stringify(def.design))throw unavailable();
}
// A listing publication extends its existing item-definition key. Item origin
// alone never establishes a payee: a player's resale uses native item bytes.
export function createCMSItemPublications(db,keys,{secret,gameSchema,centralSchema,bank=db,authorize,clock=Date.now}={}){
 const game=schema(gameSchema);if(typeof secret!=='string'||secret.length<32||typeof authorize!=='function')throw TypeError('Publication authority and signing secret required');
 return {
  async candidates(actor){
   if(!await authorize(actor,db))throw new BankError('Item publication management required.',403);
   const rows=await db.query("SELECT * FROM "+game+".dune_exchange_listings WHERE origin='jarvis-hq' ORDER BY id DESC LIMIT 1000"),out=[];
   for(const row of rows){try{
    const def=definition(row,secret),key=(await db.query('SELECT * FROM organisation_keys WHERE id=?',[def.keyId]))[0],version=(await db.query('SELECT * FROM jarvis_item_design_versions WHERE key_id=?',[def.keyId]))[0];checkVersion(key,version,def);
    const p=(await db.query('SELECT key_id FROM jarvis_item_publications WHERE key_id=?',[def.keyId]))[0];
    const priceMinor=Math.round(Number(row.price)*100);if(!Number.isSafeInteger(priceMinor)||priceMinor<1||priceMinor>100000000)continue;
    out.push({keyId:def.keyId,listingId:String(row.id),state:p?'published':'unsealed',quantity:Number(row.quantity),priceMinor,destination:'In-game Bank Treasury'});
   }catch(error){if(!(error instanceof BankError))throw error;}}
   return out;
  },
  async seal(actor,{keyId,listingId},{transactionStore=null}={}){
   if(!/^[a-f0-9-]{36}$/i.test(keyId||'')||! /^[1-9]\d{0,17}$/.test(String(listingId)))throw TypeError('Choose an existing official item publication');
   if(!await authorize(actor,db))throw new BankError('Item publication management required.',403);
   const version=(await db.query('SELECT * FROM jarvis_item_design_versions WHERE key_id=?',[keyId]))[0];if(!version)throw unavailable();
   const work=async tx=>{
    if(!await authorize(actor,tx))throw unavailable();
    const key=await tx.first('SELECT * FROM organisation_keys WHERE id=? FOR SHARE',[keyId]);
    const row=await tx.first('SELECT * FROM '+game+'.dune_exchange_listings WHERE id=? FOR UPDATE',[String(listingId)]);if(!row||row.origin!=='jarvis-hq')throw unavailable();
    const def=definition(row,secret);checkVersion(key,version,def);
    const recipient=transactionStore||bank,treasury=(await recipient.query("SELECT id,account_number,state FROM pb_accounts WHERE system_key='sys_game_treasury'"))[0];
    if(!treasury||treasury.state!=='active'||typeof treasury.account_number!=='string')throw unavailable();
    const prior=await tx.first('SELECT * FROM jarvis_item_publications WHERE key_id=?',[keyId]),initialQuantity=prior?JSON.parse(prior.binding_json).initialQuantity:Number(row.quantity);
    if(!Number.isInteger(initialQuantity)||initialQuantity<1||initialQuantity>36||Number(row.quantity)<1||Number(row.quantity)>initialQuantity)throw unavailable();
    const binding={type:'cms.item',keyId,listingId:String(row.id),sellerUuid:row.seller,origin:row.origin,material:row.material,payloadHash:digest(row.payload),price:String(row.price),initialQuantity,treasurySystemKey:'sys_game_treasury',treasuryAccountId:String(treasury.id),treasuryAccountNumber:treasury.account_number};
    const raw=JSON.stringify(binding);
    if(prior){if(prior.binding_json!==raw||prior.binding_signature!==sign(secret,raw))throw new BankError('Published item keys cannot be edited. Withdraw and publish a new revision.',409);}
    else await tx.query('INSERT INTO jarvis_item_publications(key_id,listing_id,binding_json,binding_signature,published_at) VALUES(?,?,?,?,?)',[keyId,String(row.id),raw,sign(secret,raw),clock()]);
    await tx.query("UPDATE "+game+".dune_exchange_listings SET category='cms.item' WHERE id=?",[String(row.id)]);
   };
   if(transactionStore){
    const prefix=schema(centralSchema)+'.',qualify=sql=>sql.replace(/\b(organisation_keys|jarvis_item_design_versions|jarvis_item_publications|site_accounts)\b/g,prefix+'`$1`');
    await work({query:(sql,args)=>transactionStore.query(qualify(sql),args),first:(sql,args)=>transactionStore.first(qualify(sql),args)});
   }else await db.transaction(work);
   return {keyId,listingId:String(listingId),state:'published',type:'cms.item',destination:'In-game Bank Treasury',editable:false};
  },
  async withdraw(actor,{keyId,listingId}){
   if(!/^[a-f0-9-]{36}$/i.test(keyId||'')||! /^[1-9]\d{0,17}$/.test(String(listingId)))throw TypeError('Choose an existing official publication');
   return keys.revoke({accountId:STAFF_OFFICE_ACCOUNT_ID,keyId,authorize:async(tx)=>{
    if(!await authorize(actor,tx))return false;
    const publication=await tx.first('SELECT * FROM jarvis_item_publications WHERE key_id=? FOR UPDATE',[keyId]);
    if(!publication||String(publication.listing_id)!==String(listingId))return false;
    // Existing paid delivery receipts remain untouched and payable.
    await tx.query('DELETE FROM '+game+'.dune_exchange_listings WHERE id=?',[String(listingId)]);return true;
   }});
  }
 };
}
export function createCMSItemResolver({centralSchema,secret}={}){
 const central=schema(centralSchema);if(typeof secret!=='string'||secret.length<32)throw TypeError('Publication signing secret required');
 return async(tx,row)=>{
  if(row.category!=='cms.item')return null;
  const def=definition(row,secret);
  const publication=await tx.first('SELECT * FROM '+central+'.jarvis_item_publications WHERE listing_id=? FOR SHARE',[String(row.id)]);
  if(!publication||publication.key_id!==def.keyId)throw unavailable();
  const raw=publication.binding_json,expected=sign(secret,raw);if(!/^[a-f0-9]{64}$/.test(publication.binding_signature)||!timingSafeEqual(Buffer.from(expected,'hex'),Buffer.from(publication.binding_signature,'hex')))throw unavailable();
  const b=JSON.parse(raw);
  if(!Number.isInteger(b.initialQuantity)||b.initialQuantity<1||b.initialQuantity>36||Number(row.quantity)<1||Number(row.quantity)>b.initialQuantity)throw unavailable();
  if(b.type!=='cms.item'||b.keyId!==def.keyId||b.listingId!==String(row.id)||b.sellerUuid!==row.seller||b.origin!==row.origin||b.material!==row.material||b.payloadHash!==digest(row.payload)||b.price!==String(row.price)||b.treasurySystemKey!=='sys_game_treasury')throw unavailable();
  const key=await tx.first('SELECT * FROM '+central+'.organisation_keys WHERE id=? FOR SHARE',[b.keyId]),version=await tx.first('SELECT * FROM '+central+'.jarvis_item_design_versions WHERE key_id=? FOR SHARE',[b.keyId]);
  checkVersion(key,version,def);
  if(!/^[1-9]\d{0,19}$/.test(b.treasuryAccountId)||typeof b.treasuryAccountNumber!=='string')throw unavailable();
  return {id:STAFF_OFFICE_ACCOUNT_ID,username:'Official CMS',treasurySystemKey:b.treasurySystemKey,treasuryAccountId:b.treasuryAccountId,treasuryAccountNumber:b.treasuryAccountNumber};
 };
}
