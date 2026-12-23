import {createHash,randomUUID} from 'node:crypto';
import {OFFICIAL_ACCOUNT} from './official-account.mjs';
import {canInspectAllBankAccounts} from './postbank-recipient-policy.mjs';
import {accessFor} from './permissions.mjs';
import {clanDeedAuthority,connectionReader} from './clan-deeds.mjs';
import {readCompanyDeed} from './company-deeds.mjs';
import {clanMemberLimit} from './clan-membership-policy.mjs';
import {clanAcceptanceStatements,companyAcceptanceStatements,companyMembership,MembershipError} from './membership-recruitment.mjs';
const fail=message=>{throw new MembershipError(message);};
const uuid=value=>typeof value==='string'&&/^[a-f0-9]{8}(?:-[a-f0-9]{4}){3}-[a-f0-9]{12}$/i.test(value);
export async function ownerRosterPlan(db,names,{access=user=>accessFor(db,user)}={}){
 if(!Array.isArray(names)||!names.length||names.length>10||names.some(n=>typeof n!=='string'||!/^[A-Za-z0-9_]{3,32}$/.test(n))||new Set(names.map(n=>n.toLowerCase())).size!==names.length)fail('Choose distinct registered account usernames.');
 const actor=await db.prepare("SELECT id,username,role FROM site_accounts WHERE id=? AND username='unimatrix999' AND password_hash NOT LIKE '!%'").bind(OFFICIAL_ACCOUNT.ownerId).first();
 if(!actor||!await canInspectAllBankAccounts(db,actor))fail('Existing verified Owner authority required.');
 const {results:clans}=await db.prepare('SELECT id,name,version FROM site_clans WHERE active=1 AND owner_id=?').bind(actor.id).all();
 const {results:companies}=await db.prepare("SELECT c.id,c.name,d.version FROM corrino_companies c JOIN site_company_deeds d ON d.company_id=c.id WHERE c.status='active' AND d.owner_account_id=?").bind(actor.id).all();
 if(clans.length!==1||companies.length!==1)fail('The Owner must have exactly one active owned clan and company.');
 const clan=clans[0],company=companies[0],authority=await clanDeedAuthority(db,actor.id,clan.id),deed=await readCompanyDeed(db,company.id);
 if(!authority.isOwner||!authority.canManage||authority.deed?.clan.institution_key||deed.company.institution_key||deed.company.owner_account_id!==actor.id||!deed.members.some(m=>m.id===actor.id))fail('Current ordinary clan and company owner deeds required.');
 const targets=[];
 for(const name of [...names].sort()){
  const user=await db.prepare("SELECT a.id,a.username,a.role,l.minecraft_uuid FROM site_accounts a JOIN site_game_links l ON l.user_id=a.id WHERE a.username=? AND a.password_hash NOT LIKE '!%'").bind(name).first();
  if(!user||user.id===actor.id||!uuid(user.minecraft_uuid)||!(await access(user)).nodes.includes('web.menu.game'))fail('Every target needs an active linked game account: '+name);
  const currentClan=await db.prepare('SELECT clan_id FROM site_clan_members WHERE user_id=?').bind(user.id).first(),currentCompany=await companyMembership(db,user.id);
  if(currentClan&&currentClan.clan_id!==clan.id||currentCompany&&currentCompany.id!==company.id)fail('A target already belongs to another clan or company: '+name);
  for(const [table] of [['site_clan_requests'],['site_company_requests']])if(await db.prepare(`SELECT user_id FROM ${table} WHERE user_id=? AND status='pending' LIMIT 1`).bind(user.id).first())fail('Use the existing application review for pending applicant: '+name);
  targets.push({id:user.id,username:user.username,minecraftUuid:user.minecraft_uuid,addClan:!currentClan,addCompany:!currentCompany});
 }
 const clanCount=Number((await db.prepare('SELECT COUNT(*) total FROM site_clan_members WHERE clan_id=?').bind(clan.id).first()).total),clanLimit=clanMemberLimit(authority.deed.kind);
 if(clanCount+targets.filter(t=>t.addClan).length>clanLimit||deed.memberCount+targets.filter(t=>t.addCompany).length>deed.memberLimit)fail('The existing clan or company membership limit would be exceeded.');
 return {actor,clan:{...clan,memberCount:clanCount,memberLimit:clanLimit},company:{...company,memberCount:deed.memberCount,memberLimit:deed.memberLimit},targets};
}
const binding=plan=>({actorId:plan.actor.id,clanId:plan.clan.id,companyId:plan.company.id,targets:plan.targets.map(t=>({id:t.id,uuid:t.minecraftUuid,username:t.username}))});
export async function applyOwnerRosterAdditions(db,plan,{requestId,access=user=>accessFor(db,user),clock=Date.now}={}){
 if(!uuid(requestId))fail('A stable operation UUID is required.');
 const input=binding(plan),hash=createHash('sha256').update(JSON.stringify(input)).digest('hex');
 const prior=await db.prepare('SELECT actor_id,action,details FROM account_audit WHERE id=?').bind(requestId).first();
 if(prior){if(prior.actor_id!==plan.actor.id||prior.action!=='owner-roster-additions'||JSON.parse(prior.details).inputHash!==hash)fail('Operation reference belongs to another instruction.');return {applied:false,replayed:true,requestId,...input};}
 const changes=plan.targets.some(t=>t.addClan||t.addCompany);if(!changes)return {applied:false,alreadyMembers:true,requestId,...input};
 const now=clock(),statements=[{async run(connection){
  if(connection){for(const id of [plan.actor.id,...plan.targets.map(t=>t.id)].sort()){await connection.execute('SELECT id FROM site_accounts WHERE id=? FOR UPDATE',[id]);await connection.execute('SELECT minecraft_uuid FROM site_game_links WHERE user_id=? FOR SHARE',[id]);}await connection.execute('SELECT user_id FROM org_control_principals WHERE user_id=? FOR SHARE',[plan.actor.id]);await connection.execute('SELECT id FROM site_clans WHERE id=? FOR UPDATE',[plan.clan.id]);await connection.execute('SELECT company_id FROM site_company_deeds WHERE company_id=? FOR UPDATE',[plan.company.id]);}
  const current=await ownerRosterPlan(connectionReader(db,connection),plan.targets.map(t=>t.username),{access});
  if(JSON.stringify(binding(current))!==JSON.stringify(input)||Number(current.clan.version)!==Number(plan.clan.version)||Number(current.company.version)!==Number(plan.company.version)||current.targets.some((t,i)=>t.addClan!==plan.targets[i].addClan||t.addCompany!==plan.targets[i].addCompany))fail('The account links or organisation rosters changed. Review a fresh plan.');
  return {meta:{changes:0}};
 }}];
 if(plan.targets.some(t=>t.addClan))statements.push(db.prepare('UPDATE site_clans SET version=version+1,updated_at=? WHERE id=? AND version=?').bind(now,plan.clan.id,plan.clan.version));
 if(plan.targets.some(t=>t.addCompany))statements.push(db.prepare('UPDATE site_company_deeds SET version=version+1,updated_at=? WHERE company_id=? AND version=?').bind(now,plan.company.id,plan.company.version));
 for(const target of plan.targets){
  const member={user_id:target.id};
  if(target.addClan)statements.push(...clanAcceptanceStatements({db,record:plan.clan,target:member,link:{minecraft_uuid:target.minecraftUuid},now}));
  if(target.addCompany){statements.push(...companyAcceptanceStatements({db,record:plan.company,target:member,now}));statements.push(db.prepare('INSERT INTO corrino_company_events(id,company_id,action,actor_id,details_json,created_at) VALUES(?,?,?,?,?,?)').bind(randomUUID(),plan.company.id,'membership-owner-add',plan.actor.id,JSON.stringify({target:target.username,requestId}),now));}
  if(target.addClan||target.addCompany)statements.push(db.prepare('INSERT INTO account_audit(id,actor_id,action,details,created_at) VALUES(?,?,?,?,?)').bind(randomUUID(),plan.actor.id,'owner-roster-member-add',JSON.stringify({requestId,clanId:plan.clan.id,companyId:plan.company.id,targetId:target.id,username:target.username,minecraftUuid:target.minecraftUuid,clanAdded:target.addClan,companyAdded:target.addCompany,role:'member'}),now));
 }
 // account_audit.details is VARCHAR(500). The fixed-size receipt binds the full
 // private plan; each target has a separately bounded, attributable audit row.
 statements.push(db.prepare('INSERT INTO account_audit(id,actor_id,action,details,created_at) VALUES(?,?,?,?,?)').bind(requestId,plan.actor.id,'owner-roster-additions',JSON.stringify({inputHash:hash,clanId:plan.clan.id,companyId:plan.company.id,memberCount:plan.targets.length,role:'member',source:'explicit-owner-instruction'}),now));
 await db.batch(statements);return {applied:true,requestId,...input};
}
