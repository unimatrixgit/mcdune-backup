import {STAFF_OFFICE_ACCOUNT_ID} from './organisation-keys.mjs';
import {PUBLIC_OFFICES} from './public-government.mjs';
// A published offer or a parent relation alone is not proof of a paid acquisition.
// Use the existing consumed XFR receipt and balanced, posted Postbank order.
export async function verifyDeedAcquisition(central,bank,{accountId,kind,entityId,origin,sourceKeyId=null}){
 if(origin==='conquest')return kind==='clan'&&await verifyRebellionClanAcquisition(central,{accountId,entityId,sourceKeyId});
 if(!bank||!['clan','company'].includes(kind)||origin!==(kind==='clan'?'bend-the-knee':'purchase'))return false;
 const jobs=await bank.query("SELECT j.* FROM jarvis_deed_purchases j JOIN pb_orders o ON o.id=j.id WHERE j.actor_id=? AND j.state='posted' AND o.state='posted' AND o.mode='deed' AND o.actor_id=j.actor_id AND o.source_id=j.source_account AND o.target_id=j.recipient_account AND o.amount_minor=j.price_minor",[accountId]);
 for(const j of jobs){
  let quote;try{quote=JSON.parse(j.quote_json);}catch{continue;}
  if(quote.kind!==kind||quote.entityId!==entityId||quote.keyId!==j.key_id||quote.sellerId!==j.seller_id||quote.priceMinor!==Number(j.price_minor))continue;
  const key=(await central.query("SELECT k.account_id,k.key_type,k.used_at,k.request_id,k.target_id,i.state,i.manifest_json FROM organisation_keys k JOIN jarvis_generated_instructions i ON i.key_id=k.id WHERE k.id=? AND i.action_id='relations.transfer'",[j.key_id]))[0];
  if(!key||key.account_id!==j.seller_id||key.key_type!=='entity-transfer'||key.used_at==null||key.request_id!==j.id||key.target_id!==j.parent_id||key.state!=='applied')continue;
  let m;try{m=JSON.parse(key.manifest_json);}catch{continue;}const p=m.purchase;
  if(m.operation!=='deed-sale'||m.deed?.id!==entityId||m.deed.kind!==kind||m.priceMinor!==Number(j.price_minor)||p?.requestId!==j.id||p.buyerId!==accountId||p.parent?.kind!==j.parent_kind||p.parent?.id!==j.parent_id||p.sourceAccount!==String(j.source_account)||p.recipientAccount!==String(j.recipient_account))continue;
  const entries=await bank.query('SELECT account_id,amount_minor FROM pb_entries WHERE order_id=?',[j.id]);
  if(entries.length===2&&entries.some(e=>String(e.account_id)===String(j.source_account)&&BigInt(e.amount_minor)===-BigInt(j.price_minor))&&entries.some(e=>String(e.account_id)===String(j.recipient_account)&&BigInt(e.amount_minor)===BigInt(j.price_minor)))return true;
 }
 return false;
}

const uuid=value=>typeof value==='string'&&/^[a-f0-9]{8}(?:-[a-f0-9]{4}){3}-[a-f0-9]{12}$/i.test(value);
// A current parent relation is not historical proof. Bind the consumed QST,
// recorded QSM, completed office decision and immutable relation audit instead.
export async function verifyRebellionClanAcquisition(central,{accountId,entityId,sourceKeyId}){
 if(![accountId,entityId,sourceKeyId].every(uuid))return false;
 const [row]=await central.query("SELECT i.state,i.manifest_json,i.fields_json,i.request_id declaration_request,k.account_id,k.scope_id,k.key_type,k.used_at,k.revoked_at,k.request_id execution_id,k.target_id FROM jarvis_generated_instructions i JOIN organisation_keys k ON k.id=i.key_id WHERE i.key_id=? AND i.action_id='politics.rebellion' FOR UPDATE",[sourceKeyId]);
 if(!row||row.state!=='defeated'||row.key_type!=='quest'||row.used_at==null||row.revoked_at!=null||row.target_id!==row.account_id)return false;
 let declaration,receipt,fields;
 try{({declaration,receipt}=JSON.parse(row.manifest_json));fields=JSON.parse(row.fields_json);if(!fields||typeof fields!=='object')return false;}catch{return false;}
 if(!declaration||!receipt||receipt.outcome!=='defender-victory'||receipt.actorId!==accountId||receipt.clanId!==entityId||receipt.questKeyId!==sourceKeyId||declaration.attackerClanId!==entityId||declaration.winnerId!==row.account_id||fields.clanId!==entityId||fields.officeKey!==declaration.officeKey||receipt.officeKey!==declaration.officeKey||receipt.controllingOffice!==declaration.officeKey||row.scope_id!==declaration.seasonId+':REBELLION_'+row.declaration_request||![receipt.evidenceKeyId,receipt.eventId,receipt.officeTermId,row.execution_id].every(uuid)||!Number.isSafeInteger(receipt.completedAt))return false;
 const [evidence]=await central.query("SELECT i.state,i.fields_json,i.manifest_json,k.account_id,k.key_type,k.scope_id,k.revoked_at FROM jarvis_generated_instructions i JOIN organisation_keys k ON k.id=i.key_id WHERE i.key_id=? AND i.action_id='clan.homeblock-victory' FOR UPDATE",[receipt.evidenceKeyId]);
 if(!evidence||evidence.state!=='recorded'||evidence.key_type!=='quest-milestone'||evidence.account_id!==STAFF_OFFICE_ACCOUNT_ID||evidence.revoked_at!=null||evidence.scope_id!==declaration.seasonId+':HOME_BLOCK_'+receipt.eventId)return false;
 let proof,saved;try{proof=JSON.parse(evidence.fields_json);saved=JSON.parse(evidence.manifest_json);if(!proof||!saved)return false;}catch{return false;}
 if(saved.questKeyId!==sourceKeyId||JSON.stringify(saved.proof)!==JSON.stringify(proof)||proof.confirmed!==true||proof.source!=='minecraft'||declaration.rebelHomeBlockSource!=='minecraft'||proof.outcome!=='defender-victory'||proof.mode!=='open-rebellion'||proof.questKeyId!==sourceKeyId||proof.eventId!==receipt.eventId||proof.attackerClanId!==entityId||proof.defenderClanId!==declaration.defenderClanId||proof.homeBlockId!==declaration.rebelHomeBlockId||proof.worldUuid!==declaration.rebelWorldUuid||proof.winnerUuid?.toLowerCase()!==declaration.incumbentUuid||proof.sourceTermId!==declaration.sourceTermId||proof.declaredAt!==declaration.declaredAt||!Number.isSafeInteger(proof.capturedAt)||proof.capturedAt<declaration.declaredAt||proof.capturedAt>=declaration.expiresAt||receipt.completedAt<proof.capturedAt)return false;
 const [term]=await central.query('SELECT user_id,faction,office,starts_at,expires_at FROM political_office_terms WHERE id=?',[receipt.officeTermId]),office=PUBLIC_OFFICES.find(o=>o.key===declaration.officeKey);
 if(!office||!term||term.user_id!==accountId||term.faction!==office.faction||term.office!==office.office||Number(term.starts_at)>receipt.completedAt||Number(term.expires_at)<=receipt.completedAt)return false;
 const audits=await central.query("SELECT details FROM account_audit WHERE actor_id=? AND action='entity-parent-changed' AND JSON_EXTRACT(details,'$.keyId')=? AND JSON_EXTRACT(details,'$.requestId')=?",[accountId,sourceKeyId,row.execution_id]);
 return audits.some(a=>{try{const d=JSON.parse(a.details);return d.childKind==='clan'&&d.childId===entityId&&d.parentKind==='politics'&&d.parentId===declaration.officeKey&&d.origin==='conquest';}catch{return false;}});
}
