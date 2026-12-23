import {clanDeedAuthority,clanDeedOperators} from './clan-deeds.mjs';
import {createHash} from 'node:crypto';
export function clanMailboxId(clanId){
 if(!/^[a-f0-9]{8}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{12}$/i.test(clanId))throw Error('Invalid clan identity');
 const bytes=createHash('sha1').update(Buffer.from(clanId.replaceAll('-',''),'hex')).update('dunerealms-clan-internal-mail').digest().subarray(0,16);bytes[6]=(bytes[6]&15)|80;bytes[8]=(bytes[8]&63)|128;const h=bytes.toString('hex');return `${h.slice(0,8)}-${h.slice(8,12)}-${h.slice(12,16)}-${h.slice(16,20)}-${h.slice(20)}`;
}
export async function ownClanMailbox(db,user,clanId=null){
 if(clanId){if(!/^[a-f0-9]{8}(?:-[a-f0-9]{4}){3}-[a-f0-9]{12}$/i.test(clanId))return null;const own=await db.prepare("SELECT c.id,c.name,c.tag,m.clan_role FROM site_clan_members m JOIN site_clans c ON c.id=m.clan_id WHERE m.user_id=? AND c.id=? AND m.clan_role IN ('owner','officer') AND c.active=1").bind(user.id,clanId).first();if(own)return own;if(!db.clanDeedsEnabled)return null;const authority=await clanDeedAuthority(db,user.id,clanId);if(!authority.canManage||authority.hasParent&&authority.deed?.owner?.id!==user.id)return null;return db.prepare("SELECT id,name,tag,'deed' clan_role FROM site_clans WHERE id=? AND active=1").bind(clanId).first();}
 const own=await db.prepare("SELECT c.id,c.name,c.tag,m.clan_role FROM site_clan_members m JOIN site_clans c ON c.id=m.clan_id WHERE m.user_id=? AND m.clan_role IN ('owner','officer') AND c.active=1").bind(user.id).first();if(own)return own;const operators=await clanDeedOperators(db);for(const [id,users]of operators){if(!users.includes(user.id))continue;const direct=await ownClanMailbox(db,user,id);if(direct)return direct;}return null;
}
export async function ensureClanMailbox(db,clan,broker){
 await initializeClanMail(db);
 let shared=null;
 if(db.companyDeedsEnabled){
  const prior=await db.prepare('SELECT company_id FROM site_clan_company_mail_origins WHERE clan_id=?').bind(clan.id).first();
  if(prior)shared=await db.prepare("SELECT id,slug FROM corrino_companies WHERE id=? AND status='active'").bind(prior.company_id).first();
  else if(!await db.prepare('SELECT clan_id FROM site_clan_mailboxes WHERE clan_id=?').bind(clan.id).first()){
   const {results}=await db.prepare("SELECT c.id,c.slug FROM site_clans cl JOIN site_company_deeds d ON d.owner_account_id=cl.owner_id JOIN corrino_companies c ON c.id=d.company_id AND c.status='active' JOIN site_company_mail_origins m ON m.company_id=c.id AND m.clan_id=c.id LEFT JOIN site_company_royal_mail r ON r.company_id=c.id AND r.state IN ('pending','active') WHERE cl.id=? AND cl.active=1 AND r.company_id IS NULL ORDER BY c.id LIMIT 2").bind(clan.id).all();
   if(results.length===1){await db.prepare('INSERT INTO site_clan_company_mail_origins(clan_id,company_id,created_at) VALUES(?,?,?) ON CONFLICT(clan_id) DO UPDATE SET clan_id=excluded.clan_id').bind(clan.id,results[0].id,Date.now()).run();const pinned=await db.prepare('SELECT company_id FROM site_clan_company_mail_origins WHERE clan_id=?').bind(clan.id).first();shared=await db.prepare("SELECT id,slug FROM corrino_companies WHERE id=? AND status='active'").bind(pinned.company_id).first();if(!shared)throw Error('Original shared Company mailbox is unavailable');}
  }
  if(prior&&!shared)throw Error('Original shared Company mailbox is unavailable');
 }
 if(shared){const userId=clanMailboxId(shared.id),status=await broker({action:'internal_ensure',userId,eligible:true,mailboxKind:'clan',resourceId:shared.id,localPart:'company-'+shared.slug+'.internal'});return{userId,address:status.address};}
 const userId=clanMailboxId(clan.id),slug=clan.name.normalize('NFKD').replace(/[\u0300-\u036f]/g,'').toLowerCase().replace(/[^a-z0-9]+/g,'-').replace(/^-|-$/g,'').slice(0,48);
 if(!slug)throw Error('Clan needs a mail-compatible name');
 const status=await broker({action:'internal_ensure',userId,eligible:true,mailboxKind:'clan',resourceId:clan.id,localPart:slug+'.internal'});
 await db.prepare('INSERT INTO site_clan_mailboxes(clan_id,mailbox_id,created_at) VALUES(?,?,?) ON CONFLICT(clan_id) DO UPDATE SET mailbox_id=excluded.mailbox_id').bind(clan.id,userId,Date.now()).run();return {userId,address:status.address};
}
export async function initializeClanMail(db){if(db.companyDeedsEnabled)await db.prepare('CREATE TABLE IF NOT EXISTS site_clan_company_mail_origins(clan_id CHAR(36) PRIMARY KEY,company_id CHAR(36) NOT NULL,created_at BIGINT NOT NULL)').run();await db.prepare('CREATE TABLE IF NOT EXISTS site_clan_mailboxes(clan_id CHAR(36) PRIMARY KEY,mailbox_id CHAR(36) NOT NULL UNIQUE,created_at BIGINT NOT NULL)').run();}
export async function reconcileClanMail(db,broker){
 const {results:active}=await db.prepare('SELECT id,name,tag FROM site_clans WHERE active=1').all();for(const clan of active)await ensureClanMailbox(db,clan,broker);
 const {results:removed}=await db.prepare('SELECT m.clan_id,m.mailbox_id FROM site_clan_mailboxes m LEFT JOIN site_clans c ON c.id=m.clan_id WHERE c.id IS NULL OR c.active=0').all();
 for(const row of removed){await broker({action:'internal_retire_clan',userId:row.mailbox_id,resourceId:row.clan_id});await db.prepare('DELETE FROM site_clan_mailboxes WHERE clan_id=?').bind(row.clan_id).run();}
}
