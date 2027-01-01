// Native forum projections are derived from current organisation records on
// every sign-in/identity refresh. Never accept memberships from browser input.
import {passiveOrderRecords} from './political-passive-orders.mjs';
import {readGovernmentOffices,PUBLIC_OFFICES} from './public-government.mjs';
import {activePoliticalAppointments} from './political-appointments.mjs';
import {naibSeats} from './naib-membership.mjs';
import {politicalOfficeId} from './political-office-charters.mjs';
import {createBoardDeedResolver} from './board-deed-source.mjs';
import {createBoardDelegations} from './board-control-delegation.mjs';
import {currentBoardKeyStates} from './board-state-keys.mjs';
export function projectSystemBoardAccess({clans=[],companies=[],orders=[],userId,inspectAll=false,moderateAll=false}={}){
 const grants=new Map();
 if(typeof userId!=='string'||!userId)return {version:1,inspectAll:false,moderateAll:false,organisations:[]};
 for(const clan of clans){
  if(Number(clan.active)!==1||clan.user_id!==userId||!['owner','officer','member'].includes(clan.clan_role))continue;
  grants.set('clan:'+clan.id,{kind:'clan',id:clan.id,...(typeof clan.name==='string'?{name:clan.name}:{}),read:true,post:true,manage:clan.owner_id===userId&&clan.clan_role==='owner'});
 }
 for(const company of companies){
  const deed=typeof company.owner_account_id==='string',owner=deed?company.owner_account_id===userId:company.founded_by===userId,member=deed&&company.member_user_id===userId;
  if(company.status!=='active'||!owner&&!member&&company.ceo_account_id!==userId)continue;
  // Deed owners and current CEOs manage their subtree; registered members
  // can read/post. Legacy registries retain their existing founder projection.
  grants.set('company:'+company.id,{kind:'company',id:company.id,...(typeof company.name==='string'?{name:company.name}:{}),read:true,post:true,manage:company.ceo_account_id===userId||deed&&owner});
 }
 // Existing private board storage is retained; its legacy company ID is only a storage alias.
 for(const order of orders)if(order.capabilities?.readBoards)grants.set('company:'+order.legacyBoardId,{kind:'company',id:order.legacyBoardId,name:order.name,read:true,post:order.capabilities.postBoards===true,manage:order.capabilities.manageBoards===true});
 return {version:1,inspectAll:inspectAll===true,moderateAll:moderateAll===true,organisations:[...grants.values()].sort((a,b)=>(a.kind+':'+a.id).localeCompare(b.kind+':'+b.id))};
}

export async function loadSystemBoardAccess(db,user,{inspectAll=false,moderateAll=false,clock=Date.now}={}){
 if(!user?.id)return projectSystemBoardAccess();
 const [{results:clans=[]},{results:companies=[]}]=await Promise.all([
  db.prepare('SELECT c.id,c.name,c.active,c.owner_id,m.user_id,m.clan_role FROM site_clans c JOIN site_clan_members m ON m.clan_id=c.id'+(db.boardStateKeysEnabled?' JOIN site_game_links l ON l.user_id=m.user_id AND l.minecraft_uuid=m.minecraft_uuid':'')+' WHERE m.user_id=? AND c.active=1').bind(user.id).all(),
  db.companyDeedsEnabled?db.prepare("SELECT c.id,c.name,c.status,c.founded_by,c.ceo_account_id,d.owner_account_id,m.user_id member_user_id FROM corrino_companies c JOIN site_company_deeds d ON d.company_id=c.id LEFT JOIN site_company_members m ON m.company_id=c.id AND m.user_id=? WHERE c.status='active' AND (d.owner_account_id=? OR c.ceo_account_id=? OR m.user_id=?) AND EXISTS(SELECT 1 FROM site_company_members deed_owner_member WHERE deed_owner_member.company_id=c.id AND deed_owner_member.user_id=d.owner_account_id)").bind(user.id,user.id,user.id,user.id).all():db.prepare('SELECT id,name,status,founded_by,ceo_account_id FROM corrino_companies WHERE founded_by=? OR ceo_account_id=?').bind(user.id,user.id).all()
 ]);
 // Parent-deed administration never grants membership in a child's private boards.
 const orders=await passiveOrderRecords(db,{actor:user});
 const projection=projectSystemBoardAccess({clans,companies,orders,userId:user.id,inspectAll,moderateAll});
 return db.boardStateKeysEnabled?keyedSystemBoardAccess(db,user,projection,{clock}):projection;
}

export async function keyedSystemBoardAccess(db,user,projection,{clock=Date.now}={}){
 const candidates=new Map(projection.organisations.map(o=>[o.kind+':'+o.id,o]));
 const [offices,appointments,naibs]=await Promise.all([readGovernmentOffices(db,clock()),activePoliticalAppointments(db,{userId:user.id,clock}),naibSeats(db)]);
 const officeKeys=new Set([...offices.filter(o=>o.holder?.username.toLowerCase()===String(user.username).toLowerCase()).map(o=>o.key),...appointments.filter(a=>a.appointment_type!=='imperial-steward').map(a=>a.office_key),...(naibs.some(n=>n.user_id===user.id)?PUBLIC_OFFICES.filter(o=>o.kind==='naib_chair').map(o=>o.key):[])]);
 for(const key of officeKeys){const office=PUBLIC_OFFICES.find(o=>o.key===key);if(office){const id=politicalOfficeId(key);candidates.set('politics:'+id,{kind:'politics',id,name:office.scope,read:true,post:true,manage:false});}}
 const grants=[...candidates.values()],states=await currentBoardKeyStates(db,grants),resolve=createBoardDeedResolver(db,{clock});
 const overwrites=grants.length?await db.query('SELECT d.organisation_kind,d.organisation_id FROM jarvis_board_delegations d JOIN organisation_keys k ON k.id=d.key_id WHERE d.expires_at>? AND k.revoked_at IS NULL AND k.used_at IS NULL AND ('+grants.map(()=>'(d.organisation_kind=? AND d.organisation_id=?)').join(' OR ')+')',[clock(),...grants.flatMap(o=>[o.kind,o.id])]):[];
 const delegated=new Set(overwrites.map(r=>r.organisation_kind+':'+r.organisation_id));
 const delegations=createBoardDelegations(db,null,{resolveSource:resolve,authorizeStaff:async()=>false,clock});
 const organisations=[];
 for(const grant of grants){
  const dossier=states.get(grant.kind+':'+grant.id);if(!dossier)continue;
  // Ordinary grants already use the current targeted membership/owner reads.
  // Resolve complete political authority and active overwrites only where
  // needed, rather than rereading the entire clan roster for every page view.
  if(grant.kind!=='politics'&&!delegated.has(grant.kind+':'+grant.id)){organisations.push(grant);continue;}
  try{const source=await resolve(db,grant.kind,grant.id);if(source.organisation.lifecycle!=='active'||!source.policy.members.some(m=>m.id===user.id))continue;
   const effective=await delegations.effective(grant.kind,grant.id,source);organisations.push({...grant,name:source.organisation.name,manage:effective.policy.managers.includes(user.id)});
  }catch{/* Unresolved authority denies this board without blocking other boards. */}
 }
 return {...projection,boardKeyVersion:1,organisations};
}
