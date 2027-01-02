import {createHash,randomUUID} from 'node:crypto';
import {validateCodeEdition} from '../control-panel/public/codex-code-format.mjs';
const uuid=v=>typeof v==='string'&&/^[a-f0-9]{8}(?:-[a-f0-9]{4}){3}-[a-f0-9]{12}$/i.test(v);
export class JarvisError extends Error{constructor(message,status=400){super(message);this.status=status;}}
export const JARVIS_LISTING_SCHEMA=[
 `CREATE TABLE IF NOT EXISTS jarvis_organisation_state(organisation_kind VARCHAR(16) NOT NULL,organisation_id VARCHAR(36) NOT NULL,promotion_credits INT NOT NULL DEFAULT 5,revision INT NOT NULL DEFAULT 1,PRIMARY KEY(organisation_kind,organisation_id)) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4`,
 `CREATE TABLE IF NOT EXISTS jarvis_listings(id CHAR(36) PRIMARY KEY,request_id CHAR(36) NOT NULL UNIQUE,actor_id CHAR(36) NOT NULL,organisation_kind VARCHAR(16) NOT NULL,organisation_id VARCHAR(36) NOT NULL,definition_id VARCHAR(40) NOT NULL,title VARCHAR(100) NOT NULL,message TEXT NOT NULL,organisation_name VARCHAR(120) NOT NULL,world_name VARCHAR(80) NOT NULL,fee_minor BIGINT NOT NULL,release_stage VARCHAR(8) NOT NULL,release_version VARCHAR(16) NOT NULL,season_id VARCHAR(8) NOT NULL,rarity VARCHAR(16) NOT NULL,state VARCHAR(16) NOT NULL,revision INT NOT NULL,fingerprint CHAR(64) NOT NULL,created_at BIGINT NOT NULL,updated_at BIGINT NOT NULL,INDEX jarvis_public_list(state,created_at),INDEX jarvis_org_list(organisation_kind,organisation_id,state)) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4`,
 `CREATE TABLE IF NOT EXISTS jarvis_promotion_jobs(id CHAR(36) PRIMARY KEY,listing_id CHAR(36) NOT NULL,channel VARCHAR(16) NOT NULL,state VARCHAR(16) NOT NULL,attempts INT NOT NULL DEFAULT 0,next_attempt BIGINT NOT NULL,created_at BIGINT NOT NULL,UNIQUE KEY jarvis_promotion_once(listing_id,channel),FOREIGN KEY(listing_id) REFERENCES jarvis_listings(id)) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4`
];
export async function initializeJarvisListings(store){for(const sql of JARVIS_LISTING_SCHEMA)await store.query(sql);}
export function publicJarvisListing(row){return {id:row.id,organisationKind:row.organisation_kind,organisationId:row.organisation_id,category:row.definition_id==='entity-transfer'?'deeds':row.definition_id==='events'?'events':row.organisation_kind==='company'?'company':'recruitment',type:row.definition_id==='entity-transfer'?'deeds':['clan-recruitment','company-recruitment'].includes(row.definition_id)?'recruitment':row.definition_id,title:row.title,description:row.message,owner:row.organisation_name,world:row.world_name,createdAt:Number(row.created_at),revision:Number(row.revision),state:row.state,quality:row.rarity,edition:{stage:row.release_stage,version:row.release_version,season:row.season_id}};}
// One publication ledger. Domain adapters supply current deed/capacity checks and
// the bank reservation writes use the SAME transaction as the listing and credits.
export function createJarvisListings(store,{authority,reserveFee,edition,clock=Date.now,promotionChannels=[]}){
 if(![authority,reserveFee,edition].every(f=>typeof f==='function'))throw TypeError('J.A.R.V.I.S. adapters required');
 const validScope=(kind,id)=>['clan','company','politics'].includes(kind)&&typeof id==='string'&&/^[a-z0-9_-]{1,36}$/i.test(id);
 const scope=async(actor,kind,id,review=false)=>{if(!actor?.id||!validScope(kind,id))throw new JarvisError('Choose an organisation.');const current=await authority(actor,{kind,id});if(!(current?.canPublish||review&&(current?.canReview||current?.canView)))throw new JarvisError('Current organisation deed authority is required.',403);return current;};
 return Object.freeze({
  async context(actor,{kind,id}){const current=await scope(actor,kind,id,true),rows=await store.query("SELECT * FROM jarvis_listings WHERE organisation_kind=? AND organisation_id=? ORDER BY (state='open') DESC,created_at DESC LIMIT 100",[kind,id]),credits=await store.first('SELECT promotion_credits FROM jarvis_organisation_state WHERE organisation_kind=? AND organisation_id=?',[kind,id]);const jobs=await store.query('SELECT p.listing_id,p.channel,p.state FROM jarvis_promotion_jobs p JOIN jarvis_listings l ON l.id=p.listing_id WHERE l.organisation_kind=? AND l.organisation_id=? ORDER BY p.created_at DESC LIMIT 100',[kind,id]);return {...current,kind,id,promotions:jobs.map(p=>({listingId:p.listing_id,channel:p.channel,state:p.state})),credits:current.charterKind==='basic'?Number(credits?.promotion_credits??5):null,promotionChannels,listings:rows.map(row=>({...publicJarvisListing(row),feeMinor:Number(row.fee_minor)}))};},
  async browse(){const rows=await store.query("SELECT * FROM jarvis_listings WHERE state='open' ORDER BY created_at DESC,id LIMIT 500");return rows.map(publicJarvisListing);},
  async publish(actor,input){
   if(!input||!uuid(input.requestId)||input.confirmed!==true||!validScope(input.kind,input.organisationId)||typeof input.title!=='string'||!input.title.trim()||input.title.trim().length>100||typeof input.message!=='string'||input.message.length>1000||/[\x00-\x08\x0b\x0c\x0e-\x1f\x7f]/.test(input.message)||/[\x00-\x1f\x7f]/.test(input.title)||!Number.isSafeInteger(input.expectedPriceMinor)||input.expectedPriceMinor<0)throw new JarvisError('Review a title, message and current publishing price.');
   if(input.audience!==undefined&&input.audience!=='public')throw new JarvisError('Recruitment listings are public advertisements.');
   const channels=input.channels??[];if(!Array.isArray(channels)||channels.length>2||new Set(channels).size!==channels.length||channels.some(c=>!promotionChannels.includes(c)))throw new JarvisError('Choose an available promotion channel.');
   const title=input.title.trim(),message=input.message.trim(),fingerprint=createHash('sha256').update(JSON.stringify([actor.id,input.kind,input.organisationId,title,message,input.expectedPriceMinor,input.sourceAccount||null,[...channels].sort()])).digest('hex'),origin=validateCodeEdition(await edition());
   return store.transaction(async tx=>{
    await tx.query('INSERT INTO jarvis_organisation_state(organisation_kind,organisation_id) VALUES(?,?) ON DUPLICATE KEY UPDATE organisation_id=VALUES(organisation_id)',[input.kind,input.organisationId]);
    await tx.first('SELECT * FROM jarvis_organisation_state WHERE organisation_kind=? AND organisation_id=? FOR UPDATE',[input.kind,input.organisationId]);
    const current=await scope(actor,input.kind,input.organisationId),prior=await tx.first('SELECT * FROM jarvis_listings WHERE request_id=? FOR UPDATE',[input.requestId]);
    if(prior){if(prior.fingerprint!==fingerprint||prior.actor_id!==actor.id)throw new JarvisError('The publishing reference was already used.',409);return {listing:publicJarvisListing(prior),replayed:true};}
    const quote=current.recruitment;if(!quote?.recruitmentOpen||quote.unitPriceMinor===null)throw new JarvisError('Recruitment is unavailable for this organisation.',409);
    const count=await tx.first("SELECT COUNT(*) total FROM jarvis_listings WHERE organisation_kind=? AND organisation_id=? AND state='open' AND definition_id=?",[input.kind,input.organisationId,input.kind+'-recruitment']);
    if(Number(count.total)>=quote.availablePlaces)throw new JarvisError('All available recruitment places are already advertised.',409);
    if(quote.unitPriceMinor!==input.expectedPriceMinor)throw new JarvisError('The publishing price changed. Review the current quote.',409);
    const credits=await tx.first('SELECT promotion_credits FROM jarvis_organisation_state WHERE organisation_kind=? AND organisation_id=?',[input.kind,input.organisationId]);
    if(current.charterKind==='basic'&&Number(credits.promotion_credits)<channels.length)throw new JarvisError('Insufficient promotion credits.',409);
    const id=randomUUID(),now=clock();
    if(quote.unitPriceMinor>0)await reserveFee(tx,{actor,current,sourceAccount:input.sourceAccount,amountMinor:quote.unitPriceMinor,requestId:input.requestId,listingId:id,title});
    const row={id,organisation_kind:input.kind,organisation_id:input.organisationId,definition_id:input.kind+'-recruitment',title,message,organisation_name:current.name,world_name:current.worldName||'Not selected',release_stage:origin.stage,release_version:origin.version,season_id:origin.season,rarity:'common',state:'open',revision:1,created_at:now};
    await tx.query('INSERT INTO jarvis_listings(id,request_id,actor_id,organisation_kind,organisation_id,definition_id,title,message,organisation_name,world_name,fee_minor,release_stage,release_version,season_id,rarity,state,revision,fingerprint,created_at,updated_at) VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)',[id,input.requestId,actor.id,input.kind,input.organisationId,row.definition_id,title,message,current.name,row.world_name,quote.unitPriceMinor,origin.stage,origin.version,origin.season,'common','open',1,fingerprint,now,now]);
    if(current.charterKind==='basic'&&channels.length)await tx.query('UPDATE jarvis_organisation_state SET promotion_credits=promotion_credits-?,revision=revision+1 WHERE organisation_kind=? AND organisation_id=?',[channels.length,input.kind,input.organisationId]);
    for(const channel of channels)await tx.query("INSERT INTO jarvis_promotion_jobs(id,listing_id,channel,state,next_attempt,created_at) VALUES(?,?,?,'queued',?,?)",[randomUUID(),id,channel,now,now]);
    return {listing:publicJarvisListing(row),feeMinor:quote.unitPriceMinor,paymentState:quote.unitPriceMinor?'reserved':'free',replayed:false};
   });
  },
  async publishKey(actor,keyId,{verify}={}){
   if(!uuid(keyId)||typeof verify!=='function')throw new JarvisError('A verified existing key is required.');
   const offer=await verify(actor,keyId);await scope(actor,offer.kind,offer.entityId);
   const origin=validateCodeEdition(await edition());
   return store.transaction(async tx=>{
    const prior=await tx.first('SELECT * FROM jarvis_listings WHERE request_id=? FOR UPDATE',[offer.id]);
    if(prior){if(prior.actor_id!==actor.id||prior.fingerprint!==offer.fingerprint||prior.definition_id!=='entity-transfer'||prior.state!=='open')throw new JarvisError('This sale listing reference was already used.',409);return {listing:publicJarvisListing(prior),replayed:true};}
    const fresh=await verify(actor,keyId);if(fresh.fingerprint!==offer.fingerprint)throw new JarvisError('The sale key changed.',409);
    const now=clock();
    await tx.query('INSERT INTO jarvis_listings(id,request_id,actor_id,organisation_kind,organisation_id,definition_id,title,message,organisation_name,world_name,fee_minor,release_stage,release_version,season_id,rarity,state,revision,fingerprint,created_at,updated_at) VALUES(?,?,?,?,?,?,?,?,?,?,0,?,?,?,?,\'open\',1,?,?,?)',[offer.id,offer.id,actor.id,offer.kind,offer.entityId,'entity-transfer',offer.title,offer.message,offer.organisationName,'Organisation deed',origin.stage,origin.version,origin.season,'common',offer.fingerprint,now,now]);
    return {listing:publicJarvisListing(await tx.first('SELECT * FROM jarvis_listings WHERE id=?',[offer.id])),replayed:false};
   });
  },
  async cancel(actor,{id,revision},{beforeCancel}={}){if(!uuid(id)||!Number.isSafeInteger(revision))throw new JarvisError('Choose a current listing.');return store.transaction(async tx=>{const row=await tx.first('SELECT * FROM jarvis_listings WHERE id=? FOR UPDATE',[id]);if(!row)throw new JarvisError('Listing not found.',404);await scope(actor,row.organisation_kind,row.organisation_id);if(row.state!=='open'||Number(row.revision)!==revision)throw new JarvisError('The listing changed. Refresh.',409);if(beforeCancel)await beforeCancel(row);await tx.query("UPDATE jarvis_listings SET state='cancelled',revision=revision+1,updated_at=? WHERE id=?",[clock(),id]);await tx.query("UPDATE jarvis_promotion_jobs SET state='cancelled' WHERE listing_id=? AND state='queued'",[id]);return {ok:true};});}
 });
}
