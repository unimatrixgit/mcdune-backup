import {ENTITY_RELATION_SCHEMA,ENTITY_RELATION_GUARD_SCHEMA,entityParent,entityControllers} from './entity-relations.mjs';
import {WAR_AFFILIATION_SCHEMA} from './war-affiliations.mjs';
import {COMPANY_ROYAL_MAIL_SCHEMA} from './company-royal-mail.mjs';
import {CLAIM_REGISTRY_SCHEMA} from './claim-registry.mjs';
import {JARVIS_COMPANY_REQUEST_SCHEMA} from './jarvis-request-domains.mjs';
import {randomUUID} from 'node:crypto';
import {OrganisationKeyError} from './organisation-keys.mjs';
import {clanMemberLimit} from './clan-membership-policy.mjs';

export const COMPANY_DEED_SCHEMA=[
 ENTITY_RELATION_SCHEMA,
 ENTITY_RELATION_GUARD_SCHEMA,
 WAR_AFFILIATION_SCHEMA,
 `CREATE TABLE IF NOT EXISTS site_company_institutions(company_id CHAR(36) PRIMARY KEY,institution_key VARCHAR(40) NOT NULL UNIQUE,FOREIGN KEY(company_id) REFERENCES corrino_companies(id))`,
 CLAIM_REGISTRY_SCHEMA,
 COMPANY_ROYAL_MAIL_SCHEMA,
 ...JARVIS_COMPANY_REQUEST_SCHEMA,
 `CREATE TABLE IF NOT EXISTS site_company_mail_origins (company_id CHAR(36) PRIMARY KEY,clan_id CHAR(36) NOT NULL,created_at BIGINT NOT NULL,FOREIGN KEY(company_id) REFERENCES corrino_companies(id))`,
 `CREATE TABLE IF NOT EXISTS site_company_emblems (company_id CHAR(36) PRIMARY KEY,image_blob MEDIUMBLOB NULL,version INT NOT NULL DEFAULT 0,updated_by CHAR(36) NOT NULL,updated_at BIGINT NOT NULL,FOREIGN KEY(company_id) REFERENCES corrino_companies(id))`,
 `CREATE TABLE IF NOT EXISTS site_company_relations (company_id CHAR(36) PRIMARY KEY,parent_company_id CHAR(36) NOT NULL,relation_origin VARCHAR(12) NOT NULL DEFAULT 'created',updated_at BIGINT NOT NULL,FOREIGN KEY(company_id) REFERENCES corrino_companies(id),FOREIGN KEY(parent_company_id) REFERENCES corrino_companies(id))`,
 `CREATE TABLE IF NOT EXISTS site_company_requests(company_id CHAR(36) NOT NULL,user_id CHAR(36) NOT NULL,status VARCHAR(12) NOT NULL,created_at BIGINT NOT NULL,updated_at BIGINT NOT NULL,decided_by CHAR(36) NULL,PRIMARY KEY(company_id,user_id))`,
 `CREATE TABLE IF NOT EXISTS site_company_deeds(company_id CHAR(36) PRIMARY KEY,owner_account_id CHAR(36) NOT NULL,charter_kind VARCHAR(16) NOT NULL DEFAULT 'basic',original_key_id CHAR(36) NULL UNIQUE,version INT NOT NULL DEFAULT 1,created_at BIGINT NOT NULL,updated_at BIGINT NOT NULL,FOREIGN KEY(company_id) REFERENCES corrino_companies(id),FOREIGN KEY(owner_account_id) REFERENCES site_accounts(id))`,
 `CREATE TABLE IF NOT EXISTS site_company_members(company_id CHAR(36) NOT NULL,user_id CHAR(36) NOT NULL,joined_at BIGINT NOT NULL,PRIMARY KEY(company_id,user_id),FOREIGN KEY(company_id) REFERENCES corrino_companies(id),FOREIGN KEY(user_id) REFERENCES site_accounts(id))`
];
export const companyId=value=>typeof value==='string'&&/^[a-f0-9]{8}(?:-[a-f0-9]{4}){3}-[a-f0-9]{12}$/i.test(value);

// Founder ownership is recorded once. CEO appointments are a separate, live
// management source and never overwrite ownership or consume a founding key.
export async function recordInitialCompanyDeed(tx,company,now){
 const prior=await tx.first('SELECT company_id FROM site_company_deeds WHERE company_id=? FOR UPDATE',[company.id]);if(prior)return false;
 const established=Number(company.created_at)||now;
 await tx.query("INSERT INTO site_company_deeds(company_id,owner_account_id,charter_kind,created_at,updated_at) VALUES(?,?,'basic',?,?)",[company.id,company.founded_by,established,now]);
 await tx.query('INSERT INTO site_company_members(company_id,user_id,joined_at) VALUES(?,?,?)',[company.id,company.founded_by,established]);
 await tx.query('INSERT INTO corrino_company_events(id,company_id,action,actor_id,details_json,created_at) VALUES(?,?,?,?,?,?)',[randomUUID(),company.id,'deed-established',company.founded_by,JSON.stringify({charter:'basic',source:'registered-founder'}),now]);return true;
}
export async function initializeCompanyDeeds(db,{mysql=true,clock=Date.now}={}){
 for(const sql of COMPANY_DEED_SCHEMA)await db.prepare(sql+(mysql?' ENGINE=InnoDB DEFAULT CHARSET=utf8mb4':'')).run();
 await db.query('INSERT INTO jarvis_entity_relation_guard(id) VALUES(1) ON DUPLICATE KEY UPDATE id=VALUES(id)');
 await db.transaction(async tx=>{const companies=await tx.query("SELECT c.id,c.founded_by,c.created_at FROM corrino_companies c JOIN site_accounts a ON a.id=c.founded_by LEFT JOIN site_company_deeds d ON d.company_id=c.id WHERE c.status IN ('active','pending') AND d.company_id IS NULL ORDER BY c.id FOR UPDATE");for(const company of companies)await recordInitialCompanyDeed(tx,company,clock());});
 // Pin existing companies to their original founder's single Clan mailbox.
 // Later acquisitions never rewrite this origin or migrate messages.
 await db.query("INSERT INTO site_company_mail_origins(company_id,clan_id,created_at) SELECT c.id,MIN(cl.id),? FROM corrino_companies c JOIN site_clans cl ON cl.owner_id=c.founded_by AND cl.active=1 LEFT JOIN site_company_mail_origins m ON m.company_id=c.id LEFT JOIN site_company_relations r ON r.company_id=c.id AND r.relation_origin='created' WHERE m.company_id IS NULL AND r.company_id IS NULL GROUP BY c.id HAVING COUNT(cl.id)=1 ON DUPLICATE KEY UPDATE company_id=VALUES(company_id)",[clock()]);
 db.companyDeedsEnabled=true;
}

export async function readCompanyDeed(db,id){
 const company=await db.prepare("SELECT c.id,c.slug,c.name,c.description,c.status,c.founded_by,c.ceo_account_id,d.owner_account_id,d.charter_kind,d.version,d.created_at,d.updated_at,i.institution_key FROM corrino_companies c JOIN site_company_deeds d ON d.company_id=c.id LEFT JOIN site_company_institutions i ON i.company_id=c.id WHERE c.id=? AND c.status IN ('active','pending')").bind(id).first();
 if(!company)throw Object.assign(Error('Company deed not found.'),{status:404});
 const {results:members}=await db.prepare("SELECT a.id,a.username,a.display_name,m.joined_at FROM site_company_members m JOIN site_accounts a ON a.id=m.user_id WHERE m.company_id=? ORDER BY a.username").bind(id).all();
 if(company.ceo_account_id&&!members.some(m=>m.id===company.ceo_account_id)){const ceo=await db.prepare('SELECT id,username,display_name FROM site_accounts WHERE id=?').bind(company.ceo_account_id).first();if(ceo)members.push({...ceo,joined_at:null});}
 const roster=members.map(m=>({...m,role:m.id===company.owner_account_id?'owner':m.id===company.ceo_account_id?'officer':'member'}));
 if(!['basic','original','royal'].includes(company.charter_kind)||!roster.some(m=>m.id===company.owner_account_id))throw Object.assign(Error('The company deed requires review.'),{status:409});
 return {company,controllers:await companyHierarchyControllers(db,id),members:roster,memberCount:roster.length,memberLimit:clanMemberLimit(company.charter_kind),version:Number(company.version)};
}
export function companyDeedView(deed,userId){
 const c=deed.company,own=c.owner_account_id===userId,manager=own||c.ceo_account_id===userId||deed.controllers?.includes(userId),member=deed.members.some(m=>m.id===userId);
 if(!member&&!manager)throw Object.assign(Error('Company membership or management authority required.'),{status:403});
 const controlMode=own?'owner':c.ceo_account_id===userId?'officer':deed.controllers?.includes(userId)?'parent':'member';
 const capabilities={manage:manager,boards:own||c.ceo_account_id===userId||member,mail:own||c.ceo_account_id===userId};
 return {id:c.id,slug:c.slug,name:c.name,status:c.status,charterKind:c.charter_kind,version:deed.version,createdAt:Number(c.created_at),protected:!!c.institution_key,institutionKey:c.institution_key||null,memberCount:deed.memberCount,memberLimit:deed.memberLimit,controlMode,capabilities,canManage:manager,canUpgrade:own&&c.charter_kind==='basic'&&c.status==='active',role:own?'owner':manager?'officer':'member',members:deed.members.map(m=>({username:m.username,name:m.display_name||m.username,role:m.role,joinedAt:m.joined_at==null?null:Number(m.joined_at)}))};
}

export async function upgradeOriginalCompany(db,keys,user,input){
 const {code,companyId:id,version,requestId,confirmed}=input||{};
 if(confirmed!==true||!companyId(id)||!companyId(requestId)||!Number.isSafeInteger(version)||version<1)throw TypeError('Choose your current Basic company and confirm the key upgrade.');
 return keys.consume({accountId:user.id,keyType:'company-founding',code,targetId:id,requestId,apply:async(tx,{keyId})=>{
  const c=await tx.first("SELECT c.id,c.status,d.owner_account_id,d.charter_kind,d.version FROM corrino_companies c JOIN site_company_deeds d ON d.company_id=c.id WHERE c.id=? FOR UPDATE",[id]);
  if(!c||c.status!=='active'||c.owner_account_id!==user.id||Number(c.version)!==version||c.charter_kind!=='basic')throw new OrganisationKeyError('Company ownership or charter changed. Refresh before using your key.');
  const link=await tx.first('SELECT minecraft_uuid FROM site_game_links WHERE user_id=?',[user.id]);if(!link)throw new OrganisationKeyError('Link your Minecraft account before using your founding right.');
  if(!await tx.first('SELECT user_id FROM site_company_members WHERE company_id=? AND user_id=?',[id,user.id]))throw new OrganisationKeyError('The company owner membership could not be verified.');
  const now=Date.now();await tx.query("UPDATE site_company_deeds SET charter_kind='original',original_key_id=?,version=version+1,updated_at=? WHERE company_id=?",[keyId,now,id]);
  await tx.query('INSERT INTO corrino_company_events(id,company_id,action,actor_id,details_json,created_at) VALUES(?,?,?,?,?,?)',[randomUUID(),id,'key-upgrade',user.id,JSON.stringify({charter:'original',keyId}),now]);
 }});
}

// Derived control follows current parent deeds; it never changes membership or title ownership.
export async function companyHierarchyControllers(db,id){
 // The honorary Order has a custom POL deed; never expand its narrow mother rights into company management.
 if(await db.prepare("SELECT company_id FROM site_company_institutions WHERE company_id=? AND institution_key='order-crysknife'").bind(id).first())return[];
 if(await entityParent(db,'company',id))return entityControllers(db,'company',id);
 const users=new Set(),seen=new Set([id]);let current=id;
 for(let depth=0;depth<32;depth++){
  const row=await db.prepare("SELECT c.id,c.status,d.owner_account_id,d.charter_kind FROM site_company_relations r JOIN corrino_companies c ON c.id=r.parent_company_id JOIN site_company_deeds d ON d.company_id=c.id WHERE r.company_id=?").bind(current).first();
  if(!row)return[...users];if(seen.has(row.id))throw Object.assign(Error('Company hierarchy contains a cycle.'),{status:409});seen.add(row.id);
  if(row.status!=='active'||!['original','royal'].includes(row.charter_kind))return[...users];
  if(!await db.prepare('SELECT user_id FROM site_company_members WHERE company_id=? AND user_id=?').bind(row.id,row.owner_account_id).first())throw Object.assign(Error('Parent company deed requires review.'),{status:409});
  users.add(row.owner_account_id);current=row.id;
 }throw Object.assign(Error('Company hierarchy exceeds its supported depth.'),{status:409});
}
export async function companyDeedOperators(db){
 const result=new Map();if(!db.companyDeedsEnabled)return result;
 const {results:companies}=await db.prepare("SELECT c.id,c.ceo_account_id,d.owner_account_id FROM corrino_companies c JOIN site_company_deeds d ON d.company_id=c.id WHERE c.status='active' AND EXISTS(SELECT 1 FROM site_company_members m WHERE m.company_id=c.id AND m.user_id=d.owner_account_id) LIMIT 501").all();if(companies.length>500)throw Error('Company deed registry requires a larger view.');
 for(const c of companies)result.set(c.id,[...new Set([c.owner_account_id,c.ceo_account_id,...await companyHierarchyControllers(db,c.id)].filter(Boolean))]);return result;
}
