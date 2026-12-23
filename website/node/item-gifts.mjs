import {createHash,randomBytes,randomUUID} from 'node:crypto';
import {gameAuthorized,json,validUuid} from './game-link.mjs';
import {kitGrantReceipt,kitsetDeliveryItems,signKitsetDelivery} from './kitset-grants.mjs';
import {validateItemDesign} from '../control-panel/public/item-design-model.mjs';

const hash=value=>createHash('sha256').update(value).digest('hex');
const activePerson="a.password_hash NOT LIKE '!%' AND a.role NOT IN ('system_account','official_account','memorial')";

export const ITEM_GIFT_SCHEMA=`CREATE TABLE IF NOT EXISTS jarvis_item_gifts(
 id CHAR(36) PRIMARY KEY,token_hash CHAR(64) NOT NULL UNIQUE,design_key CHAR(36) NOT NULL,
 issuer_id CHAR(36) NOT NULL,recipient_id CHAR(36) NOT NULL,recipient_uuid CHAR(36) NOT NULL,
 quantity INT NOT NULL,created_at BIGINT NOT NULL,expires_at BIGINT NOT NULL,redeemed_at BIGINT NULL,delivered_at BIGINT NULL,
 INDEX item_gift_delivery(recipient_id,recipient_uuid,redeemed_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4`;

export async function issueItemGift(db,service,actor,input,{clock=Date.now}={}){
 const {id,revision,recipient,quantity}=input;
 if(!validUuid(id)||!Number.isInteger(revision)||revision<1||typeof recipient!=='string'||!/^[A-Za-z0-9_]{1,16}$/.test(recipient)||!Number.isInteger(quantity)||quantity<1||quantity>36)throw new TypeError('Choose a saved revision, a linked Minecraft player and a quantity from 1 to 36.');
 const saved=await service.version(actor,{id,revision});
 kitsetDeliveryItems({items:[{design:saved.design,quantity}]});
 const recipients=await db.query(`SELECT a.id,l.minecraft_uuid,l.minecraft_name FROM site_game_links l JOIN site_accounts a ON a.id=l.user_id WHERE LOWER(l.minecraft_name)=LOWER(?) AND ${activePerson} LIMIT 2`,[recipient]);
 if(recipients.length!==1||!validUuid(recipients[0].minecraft_uuid))throw new TypeError('Choose one linked Minecraft player.');
 const target=recipients[0],token='ITM-'+randomBytes(16).toString('hex'),now=clock(),giftId=randomUUID(),expiresAt=now+7*86400000;
 await db.query('INSERT INTO jarvis_item_gifts(id,token_hash,design_key,issuer_id,recipient_id,recipient_uuid,quantity,created_at,expires_at) VALUES(?,?,?,?,?,?,?,?,?)',[giftId,hash(token),saved.keyId,actor.id,target.id,target.minecraft_uuid,quantity,now,expiresAt]);
 return {giftId,recipient:target.minecraft_name,expiresAt,command:'/redeem '+token,origin:'J.A.R.V.I.S. HQ'};
}

export function createGameItemRedeem(db,settings,{clock=Date.now}={}){
 return async request=>{
  if(!gameAuthorized(request,settings))return json({message:'Unauthorized'},401);
  if(request.method!=='POST')return json({message:'Method not allowed'},405);
  let input;try{input=await request.json();}catch{return json({message:'Invalid redemption request.'},400);}
  const {uuid,key}=input||{};
  if(!validUuid(uuid)||typeof key!=='string'||!/^ITM-[a-f0-9]{32}$/.test(key))return json({message:'Use /dune redeem <key>.'},400);
  const now=clock();
  const result=await db.transaction(async tx=>{
   const gift=await tx.first(`SELECT g.id,g.expires_at,g.redeemed_at FROM jarvis_item_gifts g
    JOIN site_game_links l ON l.user_id=g.recipient_id AND l.minecraft_uuid=g.recipient_uuid
    JOIN site_accounts a ON a.id=l.user_id JOIN organisation_keys k ON k.id=g.design_key
    WHERE g.token_hash=? AND g.recipient_uuid=? AND ${activePerson} AND k.revoked_at IS NULL FOR UPDATE`,[hash(key),uuid]);
   if(!gift||gift.redeemed_at==null&&Number(gift.expires_at)<=now)return false;
   if(gift.redeemed_at==null)await tx.query('UPDATE jarvis_item_gifts SET redeemed_at=? WHERE id=?',[now,gift.id]);
   return true;
  });
  return result?json({ok:true,message:'J.A.R.V.I.S. HQ accepted the gift. Keep room in your inventory for delivery.'}):json({message:'This key is invalid, expired or issued to a different player.'},409);
 };
}

export async function pendingItemGifts(db,uuid,serverKey,settings,pool,{clock=Date.now}={}){
 const rows=await db.query(`SELECT g.*,v.design_id,v.revision,v.design_json,v.fingerprint FROM jarvis_item_gifts g
  JOIN jarvis_item_design_versions v ON v.key_id=g.design_key
  JOIN site_game_links l ON l.user_id=g.recipient_id AND l.minecraft_uuid=g.recipient_uuid
  JOIN site_accounts a ON a.id=l.user_id
  WHERE g.recipient_uuid=? AND ${activePerson} AND g.redeemed_at IS NOT NULL AND g.delivered_at IS NULL ORDER BY g.redeemed_at,g.id LIMIT 64`,[uuid]);
 if(!rows.length||!pool)return [];
 const ids=rows.map(row=>kitGrantReceipt(row.id,uuid));
 const result=await pool.query({text:"SELECT id FROM dune_exchange_inventory_ops WHERE actor_uuid=$1 AND kind='kit-grant' AND id IN ("+ids.map((_,i)=>'$'+(i+2)).join(',')+')', values:[uuid,...ids],query_timeout:5000});
 const completed=new Set(result.rows.map(row=>row.id));
 const envelopes=[];
 for(const [i,row] of rows.entries()){
  if(completed.has(ids[i])){
   await db.query('UPDATE jarvis_item_gifts SET delivered_at=? WHERE id=? AND delivered_at IS NULL',[clock(),row.id]);
   continue;
  }
  if(hash(row.design_json)!==row.fingerprint)continue;
  const design=validateItemDesign(JSON.parse(row.design_json));
  const definition={key_id:row.design_key,revision:row.revision,fingerprint:row.fingerprint};
  envelopes.push(signKitsetDelivery(definition,{name:design.name,items:[{design,quantity:Number(row.quantity)}]},{
   actorId:row.issuer_id,kitsetId:row.design_id,requestId:row.id,serverKey,action:'items.design-gift',
   linked:[{uuid,accountId:row.recipient_id,receiptId:ids[i]}]
  },settings,clock()).envelope);
  if(envelopes.length===16)break;
 }
 return envelopes;
}
