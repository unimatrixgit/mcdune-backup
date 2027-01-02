import {kitsetDeliveryItems} from './kitset-grants.mjs';
import {validateKitset} from '../control-panel/public/kitset-model.mjs';
import {PUBLIC_OFFICES} from './public-government.mjs';
import {createHash} from 'node:crypto';

// Published revisions remain immutable while the editor works on a newer draft.
// The existing catalogue serves them; no payment or delivery receipt is invented.
export async function kitsetCatalogue(db,{clock=Date.now,commerce=null}={}){
 if(!db?.kitsetsEnabled)return [];
 const rows=await db.query("SELECT l.*,v.revision blueprint_revision,v.design_json,v.fingerprint,a.username FROM jarvis_kitset_listings l JOIN jarvis_kitset_versions v ON v.key_id=l.key_id AND v.kitset_id=l.kitset_id JOIN organisation_keys k ON k.id=l.key_id JOIN site_accounts a ON a.id=l.published_by WHERE k.key_type='kit-definition' AND k.revoked_at IS NULL AND (k.expires_at IS NULL OR k.expires_at>?) ORDER BY l.published_at DESC,l.kitset_id LIMIT 100",[clock()]);
 const result=[];let bytes=0;
 for(const row of rows){
  if(createHash('sha256').update(row.design_json).digest('hex')!==row.fingerprint)continue;
  let design;try{design=validateKitset(JSON.parse(row.design_json));}catch{continue;}
  if(!design.items.length)continue;
  let owner;
  if(design.owner.kind==='clan')owner=(await db.query('SELECT name FROM site_clans WHERE id=? AND active=1',[design.owner.id]))[0]?.name;
  else if(design.owner.kind==='company')owner=(await db.query("SELECT name FROM corrino_companies WHERE id=? AND status='active'",[design.owner.id]))[0]?.name;
  else owner=PUBLIC_OFFICES.find(o=>o.key===design.owner.id)?.name;
  if(!owner)continue;
  const qualities=['common','uncommon','rare','very_rare','legendary','mythic'];
  const quality=design.items.reduce((q,item)=>qualities.indexOf(item.design.quality)>qualities.indexOf(q)?item.design.quality:q,'common');
  let deliverable=true;try{kitsetDeliveryItems(design);}catch{deliverable=false;}
  const listing={listingId:row.kitset_id,listingVersion:Number(row.revision),blueprintVersion:Number(row.blueprint_revision),priceCents:Number(row.price_minor),name:design.name,sellerName:row.username,ownerName:owner.slice(0,64),quality,commerceKind:'official_sale',shopType:design.owner.kind==='clan'?'clan':design.owner.kind==='company'?'company':'office',completedSales:0,purchaseAvailable:deliverable&&commerce?await commerce.available(design.owner):false,color:'#385B49',lore:[design.items.length+' item designs · '+design.items.reduce((n,item)=>n+item.quantity,0)+' items'],kitset:design};
  const size=Buffer.byteLength(JSON.stringify(listing));if(bytes+size>262144)continue;bytes+=size;result.push(listing);
 }
 return result;
}
