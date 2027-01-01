import {boardReadStore} from './board-deed-source.mjs';
import {officeAuthority} from './political-decisions.mjs';
import {STAFF_OFFICE_ACCOUNT_ID} from './organisation-keys.mjs';
import {validUuid} from './game-link.mjs';
const fail=(message,status=409)=>{throw Object.assign(Error(message),{status});};
// Organisation permits never confer House, clan, company or military membership.
export async function passageOrganisations(raw){
 const db=boardReadStore(raw,raw),clans=await db.query("SELECT c.id,c.name FROM site_clans c JOIN site_accounts a ON a.id=c.owner_id WHERE c.active=1 AND a.password_hash NOT LIKE '!%' AND NOT EXISTS(SELECT 1 FROM site_memorials m WHERE m.user_id=a.id) ORDER BY c.id LIMIT 1001"),companies=await db.query("SELECT c.id,c.name FROM corrino_companies c JOIN site_company_deeds d ON d.company_id=c.id JOIN site_accounts a ON a.id=d.owner_account_id WHERE c.status='active' AND a.password_hash NOT LIKE '!%' AND NOT EXISTS(SELECT 1 FROM site_memorials m WHERE m.user_id=a.id) ORDER BY c.id LIMIT 1001");
 if(clans.length>1000||companies.length>1000)fail('Organisation registry requires review.',503);
 return[...clans.map(c=>({...c,kind:'clan'})),...companies.map(c=>({...c,kind:'company'}))];
}
export async function prepareOrganisationPassage(raw,payload,holder,now){
 const db=boardReadStore(raw,raw);if(!['clan','company'].includes(payload.targetKind)||!validUuid(payload.targetId))fail('Choose a current clan or company.',400);
 const table=payload.targetKind==='clan'?'site_clans':'corrino_companies';await db.first('SELECT id FROM '+table+' WHERE id=? FOR UPDATE',[payload.targetId]);
 const target=(await passageOrganisations(db)).find(o=>o.kind===payload.targetKind&&o.id===payload.targetId);if(!target)fail('Choose an active organisation with a current legal owner.',403);
 const term=await db.first('SELECT expires_at FROM political_office_terms WHERE id=?',[holder.termId]),expiresAt=Math.min(now+72*3600000,Number(term?.expires_at||0));if(expiresAt<=now)fail('Current Imperial mandate required.',403);
 return{targetKind:target.kind,targetId:target.id,targetName:target.name,expiresAt};
}
export async function hasOrganisationPassage(raw,user,now=Date.now()){
 if(!validUuid(user?.id))return false;const db=boardReadStore(raw,raw);
 const memberships=await db.query("SELECT 'clan' kind,c.id FROM site_clan_members m JOIN site_clans c ON c.id=m.clan_id JOIN site_game_links l ON l.user_id=m.user_id AND LOWER(l.minecraft_uuid)=LOWER(m.minecraft_uuid) WHERE m.user_id=? AND c.active=1 UNION SELECT 'company' kind,c.id FROM site_company_members m JOIN corrino_companies c ON c.id=m.company_id JOIN site_company_deeds d ON d.company_id=c.id WHERE m.user_id=? AND c.status='active'",[user.id,user.id]);
 if(memberships.length>1000)fail('Organisation membership requires review.',503);
 if(!memberships.length)return false;
 const rows=await db.query("SELECT d.*,k.id verified_key FROM jarvis_political_decisions d LEFT JOIN organisation_keys k ON k.id=d.key_id AND k.account_id=? AND k.key_type='entity-state' AND k.scope_id=CONCAT('state:political-decision:',d.request_id) AND k.revoked_at IS NULL WHERE d.decision_id='IMP-02' AND d.created_at<=? AND d.expires_at>? ORDER BY d.created_at DESC,d.request_id DESC LIMIT 1001",[STAFF_OFFICE_ACCOUNT_ID,now,now]);
 if(rows.length>1000)fail('Travel charter records require review.',503);
 for(const member of memberships){
  for(const row of rows){const p=JSON.parse(row.payload_json);if(p.targetKind!==member.kind||p.targetId!==member.id)continue;
   const r=JSON.parse(row.receipt_json),permit=r.organisationPassage,holder=await officeAuthority(db,{office:'emperor'},{id:row.actor_id},now);
   if(row.verified_key&&holder?.termId===row.term_id&&permit?.targetKind===member.kind&&permit.targetId===member.id&&permit.expiresAt===Number(row.expires_at)&&Number(row.expires_at)<=Number(row.created_at)+72*3600000)return true;
   // A revoked newest charter for this organisation cannot revive an older one.
   break;
  }
 }return false;
}
