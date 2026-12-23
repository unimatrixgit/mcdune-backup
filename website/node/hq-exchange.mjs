import {createHash,createHmac,timingSafeEqual} from 'node:crypto';
import {validUuid} from './game-link.mjs';
import {kitsetDeliveryItems} from './kitset-grants.mjs';

export const HQ_ORIGIN='jarvis-hq';
export const HQ_LABEL='J.A.R.V.I.S. HQ';
const seller='b17d80bc-1f96-4e02-bc5d-ffb9fa51b366';
const prefix='HQ1.';
const mac=(secret,body)=>createHmac('sha256',secret).update(prefix+body).digest('hex');
function signedHQDefinition(row,secret){
 if((row?.sellerUuid??row?.seller)!==seller||row?.origin!==HQ_ORIGIN||typeof secret!=='string'||secret.length<32||typeof row.payload!=='string'||!row.payload.startsWith(prefix))return null;
 const [format,body,signature,...extra]=row.payload.split('.');
 if(format!=='HQ1'||extra.length||!body||!/^[a-f0-9]{64}$/.test(signature||'')||!timingSafeEqual(Buffer.from(signature),Buffer.from(mac(secret,body))))return null;
 try{const data=JSON.parse(Buffer.from(body,'base64').toString('utf8'));return data.template.material.toUpperCase()===row.material?data:null;}
 catch{return null;}
}
export const signedHQDesign=(row,secret)=>signedHQDefinition(row,secret)?.design||null;
export const isHQOffer=(row,secret)=>!!signedHQDesign(row,secret);

export async function publishedHQDesigns(bank,settings){
 if(!bank||!settings.DUNE_INVENTORY_DATABASE_URL)return [];
 const url=new URL(settings.DUNE_INVENTORY_DATABASE_URL),schema=url.pathname.slice(1);
 if(url.protocol!=='mysql:'||!/^[a-z][a-z0-9_]{2,63}$/.test(schema))return [];
 const stock='`'+schema+'`.dune_exchange_listings',deliveries='`'+schema+'`.dune_exchange_deliveries';
 const rows=await bank.query('SELECT seller,origin,material,payload,id AS listing_id FROM '+stock+' WHERE seller=? AND origin=? UNION ALL SELECT seller_uuid AS seller,origin,material,payload,listing_id FROM '+deliveries+' WHERE seller_uuid=? AND origin=? ORDER BY listing_id DESC LIMIT 500',[seller,HQ_ORIGIN,seller,HQ_ORIGIN]);
 const definitions=new Map();
 for(const row of rows){
  const definition=signedHQDefinition(row,settings.GAME_LINK_SECRET);
  if(definition&&validUuid(definition.keyId)&&!definitions.has(definition.keyId))definitions.set(definition.keyId,definition);
 }
 return [...definitions.values()];
}

export async function postHQOffer(bank,service,actor,input,settings,{clock=Date.now,sealPublication}={}){
 const {id,revision,requestId,quantity,priceMinor}=input;
 if(!validUuid(id)||!validUuid(requestId)||!Number.isInteger(revision)||revision<1||!Number.isInteger(quantity)||quantity<1||quantity>36||!Number.isSafeInteger(priceMinor)||priceMinor<1||priceMinor>100000000||input.confirmed!==true)throw new TypeError('Choose a saved revision, quantity, price and confirm the listing.');
 const secret=settings.GAME_LINK_SECRET;
 let schema;try{const url=new URL(settings.DUNE_INVENTORY_DATABASE_URL);if(url.protocol==='mysql:')schema=url.pathname.slice(1);}catch{}
 if(!bank||!/^[a-z][a-z0-9_]{2,63}$/.test(schema||'')||typeof secret!=='string'||secret.length<32)throw Error('The shared Exchange is unavailable.');
 const saved=await service.version(actor,{id,revision});
 const [item]=kitsetDeliveryItems({items:[{design:saved.design,quantity}]});
 const material=item.template.material.toUpperCase();
 const body=Buffer.from(JSON.stringify({design:item.design,template:item.template,keyId:saved.keyId})).toString('base64');
 const payload=prefix+body+'.'+mac(secret,body);
 if(payload.length>65536)throw new TypeError('This item definition exceeds the Exchange limit.');
 const fingerprint=createHash('sha256').update(JSON.stringify([actor.id,saved.keyId,quantity,priceMinor])).digest('hex');
 const stock='`'+schema+'`.dune_exchange_listings',receipts='`'+schema+'`.dune_exchange_inventory_ops';
 const replay=async store=>{
  const prior=await store.first('SELECT actor_uuid,kind,fingerprint,listing_id FROM '+receipts+' WHERE id=?',[requestId]);
  if(prior){
   if(prior.kind!=='hq-publish'||prior.actor_uuid!==seller||prior.fingerprint!==fingerprint)throw Error('Publication reference already used.');
   return {listingId:String(prior.listing_id),replayed:true};
  }
 };
 try{
  return await bank.transaction(async tx=>{
   const prior=await replay(tx);if(prior)return prior;
   if(!await tx.first("SELECT id FROM pb_accounts WHERE system_key='sys_game_treasury' AND state='active' FOR SHARE"))throw Error('The In-game Bank Treasury is unavailable.');
   const inserted=await tx.query('INSERT INTO '+stock+'(seller,seller_name,origin,category,material,quantity,price,payload,display_name) VALUES(?,?,?,?,?,?,?,?,?)',[seller,HQ_LABEL,HQ_ORIGIN,'misc',material,quantity,(priceMinor/100).toFixed(2),payload,saved.design.name]);
   const listingId=String(inserted.insertId);
   if(!/^[1-9]\d*$/.test(listingId))throw Error('Exchange listing receipt unavailable.');
   if(typeof sealPublication!=='function')throw Error('Official publication sealing is unavailable.');
   await sealPublication(tx,{keyId:saved.keyId,listingId});
   // The unique receipt wins concurrent retries. A duplicate rolls back this
   // transaction’s stock insert before the committed receipt is reread.
   await tx.query("INSERT INTO "+receipts+"(id,actor_uuid,kind,fingerprint,listing_id,created_at) VALUES(?,?,'hq-publish',?,?,?)",[requestId,seller,fingerprint,listingId,clock()]);
   return {listingId,replayed:false};
  });
 }catch(error){
  if(error.code==='ER_DUP_ENTRY'){const prior=await replay(bank);if(prior)return prior;}
  throw error;
 }
}
