import {readRoyalCompanyMailbox} from './company-royal-mail.mjs';
import {clanMailboxId} from './internal-mail-clans.mjs';
import {companyId,readCompanyDeed,companyDeedView} from './company-deeds.mjs';
import {ensureClanMailbox,ownClanMailbox} from './internal-mail-clans.mjs';
// Company adapters reuse the original mailbox engine. Shared origins stay pinned;
// a separately activated Royal inbox requires its recorded, currently valid key.
export async function companyMailboxClan(db,id,seen=new Set()){
 if(seen.has(id)||seen.size>=32)throw Error('Company mailbox ancestry requires review');seen.add(id);
 const prior=await db.prepare('SELECT clan_id FROM site_company_mail_origins WHERE company_id=?').bind(id).first();if(prior)return prior.clan_id;
 const relation=await db.prepare('SELECT parent_company_id,relation_origin FROM site_company_relations WHERE company_id=?').bind(id).first();
 if(relation?.relation_origin==='created'){const clanId=await companyMailboxClan(db,relation.parent_company_id,seen);if(!clanId)return null;await db.query('INSERT INTO site_company_mail_origins(company_id,clan_id,created_at) VALUES(?,?,?) ON DUPLICATE KEY UPDATE company_id=VALUES(company_id)',[id,clanId,Date.now()]);return(await db.prepare('SELECT clan_id FROM site_company_mail_origins WHERE company_id=?').bind(id).first()).clan_id;}
 const {results}=await db.prepare("SELECT cl.id FROM corrino_companies c JOIN site_clans cl ON cl.owner_id=c.founded_by AND cl.active=1 WHERE c.id=? ORDER BY cl.id").bind(id).all();if(results.length>1)return null;const sourceId=results[0]?.id||id;
 await db.query('INSERT INTO site_company_mail_origins(company_id,clan_id,created_at) VALUES(?,?,?) ON DUPLICATE KEY UPDATE company_id=VALUES(company_id)',[id,sourceId,Date.now()]);
 return(await db.prepare('SELECT clan_id FROM site_company_mail_origins WHERE company_id=?').bind(id).first()).clan_id;
}
export async function ownCompanyMailbox(db,user,id){
 if(!db.companyDeedsEnabled||!companyId(id))return null;
 const deed=await readCompanyDeed(db,id);if(deed.company.status!=='active')return null;let view;try{view=companyDeedView(deed,user.id);}catch(error){if(error.status===403)return null;throw error;}if(!view.canManage||view.capabilities?.mail!==true)return null;
 const royal=await readRoyalCompanyMailbox(db,id);if(royal?.state==='active')return{id,name:deed.company.name,separate:true,mailboxId:royal.mailbox_id};
 const clanId=await companyMailboxClan(db,id);if(!clanId)return null;
 const clan=await db.prepare('SELECT id,name,tag FROM site_clans WHERE id=? AND active=1').bind(clanId).first();if(clan){if(!await ownClanMailbox(db,user,clanId))return null;return{id,name:deed.company.name,clanId,clan};}
 const source=await db.prepare("SELECT id,name,slug FROM corrino_companies WHERE id=? AND status='active'").bind(clanId).first();if(!source)return null;return{id,name:deed.company.name,standalone:true,source};
}
export async function ensureCompanyMailbox(company,broker,db){
 if(company.separate){const current=await readRoyalCompanyMailbox(db,company.id);if(!current||current.state!=='active'||current.mailbox_id!==company.mailboxId)throw Object.assign(Error('Royal Company mailbox authority changed'),{status:403});return{userId:current.mailbox_id};}
 if(company.standalone){const source=company.source,userId=clanMailboxId(source.id);const status=await broker({action:'internal_ensure',userId,eligible:true,mailboxKind:'clan',resourceId:source.id,localPart:'company-'+source.slug+'.internal'});return{userId,address:status.address};}
 return ensureClanMailbox(db,company.clan,broker);
}

export async function reconcileCompanyMail(db,broker){if(!db.companyDeedsEnabled)return;const {results}=await db.prepare("SELECT d.company_id,d.owner_account_id FROM site_company_deeds d JOIN corrino_companies c ON c.id=d.company_id WHERE c.status='active' ORDER BY d.company_id").all();const seen=new Set();for(const row of results){const company=await ownCompanyMailbox(db,{id:row.owner_account_id},row.company_id);if(!company)continue;const id=company.mailboxId||clanMailboxId(company.source?.id||company.clanId);if(seen.has(id))continue;await ensureCompanyMailbox(company,broker,db);seen.add(id);}}

export async function defaultCompanyMailbox(db,user){
 if(!db.companyDeedsEnabled)return null;
 const {results}=await db.prepare("SELECT c.id FROM corrino_companies c JOIN site_company_deeds d ON d.company_id=c.id WHERE c.status='active' AND (d.owner_account_id=? OR c.ceo_account_id=?) ORDER BY CASE WHEN d.owner_account_id=? THEN 0 ELSE 1 END,c.name LIMIT 100").bind(user.id,user.id,user.id).all();
 let fallback=null;for(const row of results){const company=await ownCompanyMailbox(db,user,row.id);if(!company)continue;if(company.separate)return company;if(!fallback)fallback=company;}return fallback;
}
