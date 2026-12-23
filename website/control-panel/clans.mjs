import {isClandestineInstitution} from '../node/clandestine-identity.mjs';
import {membershipRequest,membershipReview,MembershipError,clanAcceptanceStatements} from '../node/membership-recruitment.mjs';
import {JarvisError} from '../node/jarvis-listings.mjs';
import {JARVIS_CLAN_REQUEST_SCHEMA} from '../node/jarvis-clan-requests.mjs';
import {clanRecruitmentQuote} from '../node/jarvis-recruitment-policy.mjs';
import {clanMemberLimit} from '../node/clan-membership-policy.mjs';
import {normalisePalette} from './public/organisation-palette-model.mjs';
import {initializeClanCharters} from '../node/clan-charters.mjs';
import {initializeClanDeeds,clanDeedAuthority,clanDeedGuard,publicDeed,DeedError} from '../node/clan-deeds.mjs';
import {clanTitles} from './public/clan-titles.mjs';
import {ORGANISATION_MOTD_SCHEMA,readOrganisationMotd,writeOrganisationMotd,validateMotd} from '../node/organisation-motd.mjs';
import {readClanActivity} from '../node/clan-activity.mjs';
import {CLAN_INSTITUTION_SCHEMA,institutionalClanDenial} from './clan-institutions.mjs';
import {clanEmblemUrl,CLAN_EMBLEM_SCHEMA} from './clan-emblems.mjs';
import {randomUUID} from 'node:crypto';
import {CLAIM_REGISTRY_SCHEMA,seedWebClanClaimLocations} from '../node/claim-registry.mjs';
import {identity} from '../node/auth.mjs';
import {accessFor} from '../node/permissions.mjs';

export const CLAN_HOMEWORLDS=[{key:'kaladam',name:'Kaladam',realm:'House Aerdrecht'},{key:'giedermark',name:'Giedermark',realm:'House Harkveen'},{key:'kaiterhof',name:'Kaiterhof',realm:'House Korenholt'},{key:'sigmadraken_iv',name:'Sigmadraken IV',realm:'House Oordwijk'},{key:'arrakduin',name:'Arrakduin',realm:'Vrijduin'}];
const json=(value,status=200)=>Response.json(value,{status,headers:{'Cache-Control':'private, no-store'}});
const uuid=value=>typeof value==='string'&&/^[a-f0-9]{8}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{12}$/i.test(value);
class Conflict extends Error {}
const checked=statement=>({async run(connection){const result=await statement.run(connection);if(!result.meta.changes)throw new Conflict('The clan changed. Refresh and try again.');return result;}});
export const CLAN_SCHEMA=[
 `CREATE TABLE IF NOT EXISTS site_clans (id CHAR(36) PRIMARY KEY,name VARCHAR(40) NOT NULL,name_key VARCHAR(80) NOT NULL UNIQUE,tag VARCHAR(6) NOT NULL UNIQUE,description TEXT NOT NULL,home_world VARCHAR(32) NULL,owner_id CHAR(36) NULL,active INTEGER NOT NULL DEFAULT 1,version INTEGER NOT NULL DEFAULT 1,created_at BIGINT NOT NULL,updated_at BIGINT NOT NULL,FOREIGN KEY(owner_id) REFERENCES site_accounts(id))`,
 `CREATE TABLE IF NOT EXISTS site_clan_members (user_id CHAR(36) PRIMARY KEY,minecraft_uuid CHAR(36) NULL UNIQUE,clan_id CHAR(36) NOT NULL,clan_role VARCHAR(12) NOT NULL,joined_at BIGINT NOT NULL,FOREIGN KEY(user_id) REFERENCES site_accounts(id),FOREIGN KEY(clan_id) REFERENCES site_clans(id))`,
 `CREATE TABLE IF NOT EXISTS site_clan_requests (clan_id CHAR(36) NOT NULL,user_id CHAR(36) NOT NULL,status VARCHAR(12) NOT NULL,created_at BIGINT NOT NULL,updated_at BIGINT NOT NULL,decided_by CHAR(36) DEFAULT NULL,PRIMARY KEY(clan_id,user_id),FOREIGN KEY(clan_id) REFERENCES site_clans(id),FOREIGN KEY(user_id) REFERENCES site_accounts(id))`
];
CLAN_SCHEMA.push(...JARVIS_CLAN_REQUEST_SCHEMA,CLAN_EMBLEM_SCHEMA,CLAN_INSTITUTION_SCHEMA,ORGANISATION_MOTD_SCHEMA,CLAIM_REGISTRY_SCHEMA);
export async function initializeClans(db,{mysql=true}={}){for(const sql of CLAN_SCHEMA)await db.prepare(sql+(mysql?' ENGINE=InnoDB DEFAULT CHARSET=utf8mb4':'')).run();if(mysql){const column=await db.prepare("SELECT COLUMN_NAME FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='site_clans' AND COLUMN_NAME='home_world'").first();if(!column)try{await db.prepare('ALTER TABLE site_clans ADD COLUMN home_world VARCHAR(32) NULL').run();}catch(e){if(e.errno!==1060&&e.code!=='ER_DUP_FIELDNAME')throw e;}}await initializeClanCharters(db,{mysql});await initializeClanDeeds(db,{mysql});await seedWebClanClaimLocations(db);}

/** Website clan membership only; never grants a website staff rank or claims game synchronization. */
export function createClans(db,{origin='https://cp.dunerealms.com',authenticate=request=>identity(request,db),access=user=>accessFor(db,user),onClanCreated=async()=>{},onClanDeleted=async()=>{},requestIntegration=null}={}){
 const membership=id=>db.prepare('SELECT clan_id,clan_role FROM site_clan_members WHERE user_id=?').bind(id).first();
 const institution=id=>db.prepare('SELECT institution_key,member_limit,franchise_terms,recruitment_open,custodian_user_id FROM site_clan_institutions WHERE clan_id=?').bind(id).first();
 const clan=id=>db.prepare('SELECT id,name,tag,description,home_world,owner_id,version,created_at,updated_at FROM site_clans WHERE id=? AND active=1').bind(id).first();
 const publicClan=row=>{const {owner_id,...safe}=row;return {...safe,homeworldName:CLAN_HOMEWORLDS.find(w=>w.key===row.home_world)?.name||null,realm:CLAN_HOMEWORLDS.find(w=>w.key===row.home_world)?.realm||null,emblem:clanEmblemUrl(row.id,row.emblemVersion||0)};};
 return async request=>{
  const url=new URL(request.url),match=url.pathname.match(/^\/api\/clans(?:\/([a-f0-9-]{36}))?$/i);
  if(!match||isClandestineInstitution('clan',match[1]))return json({message:'Not found'},404);
  if(!['GET','POST'].includes(request.method))return json({message:'Method not allowed'},405);
  const user=await authenticate(request);if(!user)return json({message:'Sign in to use the Clan Center.'},401);
  const rights=await access(user);if(!rights.nodes.includes('web.menu.game'))return json({message:'Game account access is required.'},403);
  const link=await db.prepare('SELECT minecraft_uuid FROM site_game_links WHERE user_id=?').bind(user.id).first(),linked=!!link?.minecraft_uuid;
  const own=await membership(user.id);
  if(request.method==='GET'){
   if(!match[1]){
    const {results}=await db.prepare(`SELECT c.id,c.name,c.tag,c.description,c.home_world,c.version,c.created_at,(SELECT a.username FROM site_accounts a WHERE a.id=c.owner_id) owner_username,(SELECT a.display_name FROM site_accounts a WHERE a.id=c.owner_id) owner_name,COALESCE((SELECT ch.charter_kind FROM site_clan_charters ch WHERE ch.clan_id=c.id),'basic') charter_kind,i.institution_key,i.member_limit,(SELECT COUNT(*) FROM site_clan_members m WHERE m.clan_id=c.id) AS member_count FROM site_clans c LEFT JOIN site_clan_institutions i ON i.clan_id=c.id WHERE c.active=1 ORDER BY c.name_key,c.id LIMIT 500`).all();
    const {results:applications}=await db.prepare("SELECT r.clan_id,r.status,c.name,c.tag FROM site_clan_requests r JOIN site_clans c ON c.id=r.clan_id WHERE r.user_id=? AND r.status='pending' AND c.active=1 ORDER BY r.created_at DESC").bind(user.id).all();
    return json({homeworlds:CLAN_HOMEWORLDS,clans:results.filter(row=>!isClandestineInstitution('clan',row.id)).map(row=>({...row,memberLimit:clanMemberLimit(row.charter_kind,row.institution_key?row.member_limit:null),homeworldName:CLAN_HOMEWORLDS.find(w=>w.key===row.home_world)?.name||null,realm:CLAN_HOMEWORLDS.find(w=>w.key===row.home_world)?.realm||null,emblem:clanEmblemUrl(row.id)})),membership:own,applications,linked,username:user.username});
   }
   const record=await clan(match[1]);if(!record)return json({message:'Clan not found.'},404);
   const charter=await institution(record.id);record.institution=charter?{key:charter.institution_key,memberLimit:Number(charter.member_limit),franchiseTerms:Number(charter.franchise_terms),protected:true,recruitmentOpen:false}:null;
   const emblem=await db.prepare('SELECT version,image_blob IS NOT NULL AS has_image FROM site_clan_emblems WHERE clan_id=?').bind(record.id).first();record.emblemVersion=Number(emblem?.version||0);record.hasEmblem=!!emblem?.has_image;record.emblem=clanEmblemUrl(record.id,record.emblemVersion);
   const authority=await clanDeedAuthority(db,user.id,record.id);record.charterKind=authority.deed?.kind||'basic';record.memberLimit=clanMemberLimit(record.charterKind,record.institution?.memberLimit??null);record.colors=authority.deed?.colors||normalisePalette(undefined,record.home_world);record.titles=clanTitles({...record,institution:record.institution});record.deed=authority.deed?publicDeed(authority.deed):null;
   const {results:members}=await db.prepare("SELECT a.username,m.clan_role,m.joined_at FROM site_clan_members m JOIN site_accounts a ON a.id=m.user_id WHERE m.clan_id=? ORDER BY CASE m.clan_role WHEN 'owner' THEN 0 WHEN 'officer' THEN 1 ELSE 2 END,a.username").bind(record.id).all();
   record.recruitment=clanRecruitmentQuote({charterKind:record.charterKind,memberCount:members.length,protectedInstitution:!!record.institution,institutionLimit:record.institution?.memberLimit??null});
   const role=own?.clan_id===record.id?own.clan_role:null,canReview=linked&&!record.institution&&(['owner','officer'].includes(role)||authority.canManage);
   const requests=canReview?(await db.prepare("SELECT a.username,r.created_at FROM site_clan_requests r JOIN site_accounts a ON a.id=r.user_id WHERE r.clan_id=? AND r.status='pending' ORDER BY r.created_at,a.username").bind(record.id).all()).results:[];
   record.motd=role?await readOrganisationMotd(db,'clan',record.id):null;
   let activity=[],activityStatus=role?'available':'restricted';
   if(role){try{activity=await readClanActivity(db,record.id);}catch{activityStatus='unavailable';}}
   return json({clan:publicClan(record),members,requests,role,canReview,canManage:linked&&authority.canManage&&!record.institution,linked,activity,activityStatus});
  }
  if(request.headers.get('origin')!==origin)return json({message:'Request origin rejected.'},403);
  let body;try{body=await request.json();}catch{return json({message:'Invalid request.'},400);}
  if(!body||typeof body!=='object')return json({message:'Invalid request.'},400);
  const action=body.action,now=Date.now();
  if(!['create','request','withdraw','review','role','remove','transfer','leave','edit','archive','motd'].includes(action))return json({message:'Unknown clan action.'},400);
  if(!linked&&!['leave','withdraw'].includes(action))return json({message:'Link your Minecraft account before creating, joining or managing a clan.'},403);
  const audit=(clanId,detail)=>db.prepare('INSERT INTO account_audit(id,actor_id,action,details,created_at) VALUES(?,?,?,?,?)').bind(randomUUID(),user.id,'clan-'+action,JSON.stringify({clanId,...detail}),now);
  function fields(){
   const name=typeof body.name==='string'?body.name.normalize('NFKC').trim().replace(/\s+/g,' '):'',tag=typeof body.tag==='string'?body.tag.trim().toUpperCase():'',description=typeof body.description==='string'?body.description.trim():'';
   if(!/^[\p{L}\p{N}][\p{L}\p{N} '\u2019-]{2,39}$/u.test(name)||!(/^[A-Z0-9]{2,6}$/).test(tag)||description.length>1000||/[\x00-\x08\x0b\x0c\x0e-\x1f]/.test(description))return null;
   const homeWorld=body.homeWorld==null||body.homeWorld===''?null:body.homeWorld;if(homeWorld!==null&&!CLAN_HOMEWORLDS.some(w=>w.key===homeWorld))return null;let colors;try{colors=normalisePalette(body.colors,homeWorld);}catch{return null;}return {name,nameKey:name.toLowerCase(),tag,description,homeWorld,colors};
  }
  try{
   if(action==='create'){
    if(own)return json({message:'Leave your current clan before creating another.'},409);
    const data=fields();if(!data)return json({message:'Use a clan name of 3–40 letters/numbers, a tag of 2–6 letters/numbers, and a description up to 1,000 characters.'},400);
    const recent=await db.prepare("SELECT COUNT(*) AS total FROM account_audit WHERE actor_id=? AND action='clan-create' AND created_at>?").bind(user.id,now-86400000).first();if(Number(recent.total)>=3)return json({message:'You can create at most three clans in 24 hours.'},429);
    const id=randomUUID();await db.batch([
     db.prepare('INSERT INTO site_clans(id,name,name_key,tag,description,home_world,owner_id,active,version,created_at,updated_at) VALUES(?,?,?,?,?,?,?,1,1,?,?)').bind(id,data.name,data.nameKey,data.tag,data.description,data.homeWorld,user.id,now,now),
     db.prepare("INSERT INTO site_clan_members(user_id,minecraft_uuid,clan_id,clan_role,joined_at) VALUES(?,?,?,'owner',?)").bind(user.id,link.minecraft_uuid,id,now),db.prepare('INSERT INTO site_clan_deeds(clan_id,primary_color,secondary_color,trim_color,updated_at) VALUES(?,?,?,?,?)').bind(id,data.colors.primary,data.colors.secondary,data.colors.trim,now),audit(id,{tag:data.tag})
    ]);await onClanCreated({id,name:data.name,tag:data.tag}).catch(()=>console.error('Clan mailbox creation pending reconciliation'));return json({ok:true,clanId:id},201);
   }
   if(!uuid(body.clanId)||!Number.isSafeInteger(body.version)||body.version<1)return json({message:'Choose a current clan record and refresh before submitting.'},400);
   const record=await clan(body.clanId);if(!record)return json({message:'Clan not found.'},404);
   const charter=await institution(record.id),denial=institutionalClanDenial(charter,action,body);if(denial)return json({message:denial},403);
   const role=own?.clan_id===record.id?own.clan_role:null,deedRights=await clanDeedAuthority(db,user.id,record.id);
   const lock=()=>{
    const restricted=action==='review'&&!deedRights.canManage?" AND EXISTS (SELECT 1 FROM site_clan_members guard_member WHERE guard_member.clan_id=site_clans.id AND guard_member.user_id=? AND guard_member.clan_role IN ('owner','officer'))":action==='leave'?" AND EXISTS (SELECT 1 FROM site_clan_members guard_member WHERE guard_member.clan_id=site_clans.id AND guard_member.user_id=? AND guard_member.clan_role IN ('officer','member'))":['edit','archive','role','remove','transfer','motd'].includes(action)?'':'';
    const args=[now,record.id,body.version];if(restricted)args.push(user.id);
    const statement=checked(db.prepare('UPDATE site_clans SET version=version+1,updated_at=? WHERE id=? AND active=1 AND version=?'+restricted).bind(...args));
    return (["edit","archive","role","remove","transfer","motd"].includes(action)||action==='review'&&deedRights.canManage)?{async run(c){await clanDeedGuard(db,user.id,record.id).run(c);return statement.run(c);}}:statement;
   };
   if(action==='request'){
    await db.batch(await membershipRequest({db,kind:'clan',user,record,body,now,hasMembership:!!own,lock,audit:details=>audit(record.id,details),integration:requestIntegration}));
   }else if(action==='withdraw'){
    await db.batch([lock(),checked(db.prepare("UPDATE site_clan_requests SET status='withdrawn',updated_at=? WHERE clan_id=? AND user_id=? AND status='pending'").bind(now,record.id,user.id)),...(requestIntegration?.withdraw({user,record,now})||[]),audit(record.id,{})]);
   }else if(action==='leave'){
    if(!role)return json({message:'You are not a member of this clan.'},403);
    if(role==='owner')return json({message:'Transfer ownership or archive the clan before leaving.'},409);
    await db.batch([lock(),checked(db.prepare('DELETE FROM site_clan_members WHERE clan_id=? AND user_id=?').bind(record.id,user.id)),audit(record.id,{})]);
   }else if(action==='review'){
    await db.batch(await membershipReview({db,kind:'clan',user,record,body,now,canReview:['owner','officer'].includes(role)||deedRights.canManage,lock,audit:details=>audit(record.id,details),integration:requestIntegration,access,accept:async({target,link})=>clanAcceptanceStatements({db,record,target,link,now})}));await requestIntegration?.afterReview?.().catch(()=>console.error('Recruitment completion pending reconciliation'));
   }else{
    if(!deedRights.canManage)return json({message:'Only this clan’s owner can perform that action.'},403);
    if(action==='motd'){
     let message;try{message=validateMotd(body.message);}catch(error){return json({message:error.message},400);}
     if(charter)return json({message:'Protected institution messages require institution management.'},403);
     await db.batch([lock(),writeOrganisationMotd(db,{organisationKind:'clan',organisationId:record.id,message,actorId:user.id,now}),audit(record.id,{cleared:!message})]);
    }else if(action==='edit'){
     if(Object.hasOwn(body,'homeWorld')&&body.homeWorld!==record.home_world){const claim=await db.prepare("SELECT snapshot_json FROM site_claim_registry WHERE organisation_kind='clan' AND organisation_id=?").bind(record.id).first();if(claim&&['minecraft','relocating'].includes(JSON.parse(claim.snapshot_json).source))return json({message:'Move the registered Home Block through Claims before changing its homeworld.'},409);}
     const data=fields();if(!data)return json({message:'Enter a valid clan name, tag and description.'},400);
     await db.batch([lock(),db.prepare('UPDATE site_clans SET name=?,name_key=?,tag=?,description=?,home_world=? WHERE id=?').bind(data.name,data.nameKey,data.tag,data.description,Object.hasOwn(body,'homeWorld')?data.homeWorld:record.home_world,record.id),...(Object.hasOwn(body,'colors')?[db.prepare('UPDATE site_clan_deeds SET primary_color=?,secondary_color=?,trim_color=?,version=version+1,updated_at=? WHERE clan_id=?').bind(data.colors.primary,data.colors.secondary,data.colors.trim,now,record.id)]:[]),audit(record.id,{tag:data.tag,homeWorld:Object.hasOwn(body,'homeWorld')?data.homeWorld:record.home_world})]);
    }else if(action==='archive'){
     if(body.confirmTag!==record.tag)return json({message:'Type the clan tag to confirm archiving.'},400);
     await db.batch([lock(),db.prepare('UPDATE site_clans SET active=0 WHERE id=?').bind(record.id),db.prepare('DELETE FROM site_clan_members WHERE clan_id=?').bind(record.id),db.prepare("UPDATE site_clan_requests SET status='closed',updated_at=? WHERE clan_id=? AND status='pending'").bind(now,record.id),audit(record.id,{tag:record.tag})]);
     await onClanDeleted(record).catch(()=>console.error('Clan mailbox removal pending reconciliation'));
    }else{
     if(typeof body.target!=='string')return json({message:'Choose a clan member.'},400);
     const target=await db.prepare('SELECT m.user_id,m.clan_role FROM site_clan_members m JOIN site_accounts a ON a.id=m.user_id WHERE m.clan_id=? AND a.username=?').bind(record.id,body.target).first();if(!target)return json({message:'Clan member not found.'},404);
     if(target.clan_role==='owner')return json({message:'The registered owner cannot be removed or demoted.'},409);
     if(target.user_id===user.id)return json({message:'Use transfer ownership or leave for your own membership.'},409);
     const statements=[lock()];
     if(action==='role'){
      if(!['officer','member'].includes(body.role))return json({message:'Choose Officer or Member.'},400);
      statements.push(checked(db.prepare('UPDATE site_clan_members SET clan_role=? WHERE clan_id=? AND user_id=?').bind(body.role,record.id,target.user_id)));
     }else if(action==='remove')statements.push(checked(db.prepare('DELETE FROM site_clan_members WHERE clan_id=? AND user_id=?').bind(record.id,target.user_id)));
     else if(action==='transfer')statements.push(checked(db.prepare("UPDATE site_clan_members SET clan_role='officer' WHERE clan_id=? AND user_id=?").bind(record.id,record.owner_id)),checked(db.prepare("UPDATE site_clan_members SET clan_role='owner' WHERE clan_id=? AND user_id=?").bind(record.id,target.user_id)),db.prepare('UPDATE site_clans SET owner_id=? WHERE id=?').bind(target.user_id,record.id));
     statements.push(audit(record.id,{target:body.target,role:body.role||null}));await db.batch(statements);
    }
   }
   return json({ok:true,clanId:record.id});
  }catch(error){
   if(error instanceof MembershipError)return json({message:error.message},error.status);
   if(error instanceof JarvisError)return json({message:error.message},error.status);
   if(error instanceof DeedError)return json({message:error.message},error.status);
   if(error instanceof Conflict)return json({message:error.message},409);
   if(error.code==='ER_DUP_ENTRY'||/UNIQUE constraint|duplicate entry/i.test(error.message))return json({message:'That clan name/tag is reserved, or the player already belongs to a clan. Refresh before retrying.'},409);
   throw error;
  }
 };
}
