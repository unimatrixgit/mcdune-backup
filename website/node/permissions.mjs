import {JARVIS_IDENTITY,isJarvisIdentity} from './jarvis-identity.mjs';
import {organisationRuntimeAccess} from './organisation-runtime.mjs';
export const NODES={
 'dunestaff.fly':'Toggle your own staff flight',
 'dunestaff.vanish':'Toggle your own staff vanish',
 'dunestaff.vanish.see':'See vanished staff',
 'web.jarvis.clans.reset':'Issue and redeem fixed protected-clan roster reset keys',
 'web.jarvis.keys.view':'Browse JARVIS masterkey templates',
 'web.jarvis.accounts.test-identity':'Issue and redeem synthetic test identities for unlinked accounts',
 'web.progression.xp.correct':'Issue support-approved XP correction instruments',
 'web.progression.seasons.manage':'Manage sealed seasonal XP transfers',
 'web.projects.review':'Review and fund server projects from the Tax treasury',
 'web.forum.admin':'Native Forum administration (Dev service only after migration)',
 'web.tickets.support':'Work Customer Support tickets',
 'web.tickets.sales':'Work Sales and Account Services tickets',
 'web.tickets.network':'Work IT Operations tickets',
 'web.tickets.dev':'Work Engineering tickets',
 'web.tickets.legal':'Work Legal and Compliance tickets',
 'web.payroll.manage':'Manage P&O payroll (Big Four only)',
 'web.bank.projects.approve':'Approve Support requests for temporary project bank accounts',
 'cp.menu.staffmanual':'Read the staff manual',
 'cp.menu.items':'Custom item designer page','cp.items.manage':'Design and publish custom items','dune.items.give':'Issue registered custom items',
 'cp.menu.game':'Game identity page','cp.menu.inventory':'Inventory & sales page','cp.menu.rewards':'Reward codes page','cp.menu.security':'Account security page','cp.menu.administration':'Administration page','cp.menu.servers':'Servers page','cp.menu.permissions':'Ranks & permissions page',
 'cp.accounts.view':'View website accounts','cp.accounts.revoke':'Revoke account sessions','cp.accounts.assign':'Assign account ranks','cp.community.manage':'Manage community funding goals','cp.ranks.manage':'Create ranks and edit the permission matrix',
 'cp.servers.view':'View server status','cp.servers.logs':'Read server logs','cp.servers.power':'Start, stop and restart servers','cp.servers.console':'Send server console commands',
 'dune.admin':'DuneCore administration','dune.staff.open':'Open staff GUI','dune.staff.history':'View punishment history','dune.staff.kick':'Kick players','dune.staff.warn':'Warn players','dune.staff.mute':'Mute players','dune.staff.ban.local':'Ban from one server','dune.staff.ban.network':'Ban from the network',
 'duneess.basics':'Essentials player commands','duneess.travel':'Guild travel','duneess.tokens.buy':'Buy guild tokens','duneess.exchange':'Exchange shop','duneess.shops.use':'Use NPC shops',
 'duneess.chat.network':'Local / Proxy chat','duneess.chat.nearby':'Nearby chat · 50 blocks','duneess.chat.team':'Team chat','duneess.chat.faction':'House chat','duneess.chat.imperial':'Imperial chat','duneess.chat.colors':'Chat colours and gradients','duneess.chat.format':'Advanced chat formatting',
 'duneprotect.inspect':'Inspect block history','duneprotect.lookup':'Look up changes','duneprotect.rollback':'Roll back changes','duneprotect.restore':'Restore changes','duneprotect.regions':'Manage protected regions','duneprotect.worldedit':'Use WorldEdit tools',
 'dunelobby.visit':'Visit lobby','dunelobby.build':'Build in protected lobby','dunelobby.admin':'Lobby administration'
};

// Registered permissions; registration does not grant access.
const EXTRA_PERMISSION_NODES = [
 'dune.atelier.redeem','dune.atelier.view',
 'dune.ban.global','dune.ban.local',
 'dune.moderation.ban','dune.moderation.unban',
 'dune.quests.admin','dune.quests.view',
 'dune.tickets.staff','dune.tickets.view',
 'dune.unban.global','dune.unban.local',
 'web.accounts.assign','web.community.manage',
 'web.items.manage','web.luckperms.edit','web.luckperms.view',
 'web.menu.inventory','web.menu.items','web.menu.luckperms',
 'web.menu.permissions','web.menu.servers',
 'web.ranks.manage','web.servers.console',
 'web.servers.logs','web.servers.power','web.servers.view'
];

// RBAC v2: the canonical CP web permission catalogue. Registration alone never grants a permission.
const WEB_PERMISSION_CATALOGUE = [
 'web.menu.game','web.menu.inventory','web.menu.rewards','web.menu.security',
 'web.menu.administration','web.menu.staffmanual','web.menu.items','web.menu.permissions',
 'web.menu.servers','web.menu.luckperms','web.menu.tickets','web.menu.posts',
 'web.menu.bans','web.menu.forum','web.menu.exchange','web.exchange.view','web.exchange.manage',
 'web.bank.personal.view','web.bank.staff.view','web.bank.staff.deposit','web.bank.staff.manage','web.bank.staff.clients',
 'web.accounts.view','web.accounts.revoke','web.accounts.assign','web.ranks.manage',
 'web.community.manage','web.shop.support','web.tickets.staff','web.tickets.admin',
 'web.forum.moderate','web.bans.view','web.bans.manage','web.bans.evidence','web.bans.tickets','web.tickets.appeals','web.quests.view','web.quests.manage',
 'web.git.admin','web.mail.internal.view','web.servers.view','web.servers.logs',
 'web.servers.power','web.servers.console','web.luckperms.view','web.luckperms.edit',
 'web.items.manage','web.posts.view','web.posts.edit','web.posts.publish'
];
EXTRA_PERMISSION_NODES.push(...WEB_PERMISSION_CATALOGUE);
for (const node of EXTRA_PERMISSION_NODES) {
 if (!Object.hasOwn(NODES,node)) NODES[node] = node;
}

// Explicit role policies: legacy cp.* grants are translated to their web.* counterparts.
const WEB_BASIC=['web.menu.game','web.menu.inventory','web.menu.rewards','web.menu.security','web.bank.personal.view'];
const WEB_STAFF=['web.menu.staffmanual','web.menu.tickets','web.tickets.staff','web.menu.bans','web.bans.view'];
const WEB_CORE=['web.menu.administration','web.menu.items','web.items.manage','web.menu.permissions','web.ranks.manage','web.menu.servers','web.servers.view','web.servers.logs','web.bank.staff.view'];
// Default grants are persisted in cp_ranks and may be revoked; never re-add them at request time.
const basic=['web.bank.personal.view','cp.menu.game','cp.menu.inventory','cp.menu.rewards','cp.menu.security','duneess.basics','duneess.travel','duneess.tokens.buy','duneess.exchange','duneess.shops.use','duneess.chat.network','duneess.chat.nearby','duneess.chat.team','duneess.chat.faction','dunelobby.visit'];
const staff=[...basic,'web.tickets.staff','cp.menu.staffmanual','cp.menu.administration','cp.accounts.view','cp.accounts.revoke','cp.community.manage','dune.staff.open','dune.staff.history','dune.staff.kick','dune.staff.warn','dune.staff.mute','duneprotect.inspect','duneprotect.lookup'];
const core=[...staff,'web.bank.staff.view','cp.menu.items','cp.items.manage','dune.items.give','cp.menu.servers','cp.menu.permissions','cp.accounts.assign','cp.ranks.manage','cp.servers.view','cp.servers.logs','cp.servers.power','cp.servers.console','dune.admin','dune.staff.ban.local','dune.staff.ban.network','duneess.chat.imperial','duneess.chat.colors','duneess.chat.format','duneprotect.rollback','duneprotect.restore','duneprotect.regions','duneprotect.worldedit','dunelobby.build','dunelobby.admin'];
export const DEFAULT_RANKS=[
 {key:'user',label:'User',level:10,kind:'access',nodes:basic},
 {key:'vip',label:'VIP',level:20,kind:'access',nodes:[...basic,'duneess.chat.colors']},
 {key:'crysknife',label:'Order of the Crysknife',level:5,kind:'order',nodes:[]},
 {key:'staff',label:'Staff',level:50,kind:'access',nodes:staff},
 {key:'corestaff',label:'Corestaff',level:80,kind:'access',nodes:core},
 {key:'owners',label:'Owners',level:100,kind:'access',nodes:Object.keys(NODES)},
 ...['aerdrecht','harkveen','korenholt','oordwijk','vrijduin','vaerkring'].map(key=>({key:'house_'+key,label:({aerdrecht:'Atreides',harkveen:'Harkonnen',korenholt:'Corrino',oordwijk:'Ordos',vrijduin:'Fremen',vaerkring:'Spacing Guild'})[key],level:1,kind:'house',nodes:[]})),
 ...['spice_smuggler','water_smuggler'].map(key=>({key:'path_'+key,label:key.replaceAll('_',' '),level:1,kind:'path',nodes:[]})),
 ...['emperor','house_leader','specerhuis','welvaart','guild_staff','landsraad'].map(key=>({key:'office_'+key,label:key.replaceAll('_',' '),level:2,kind:'office',nodes:['duneess.chat.imperial']}))
];
export async function rankFor(db,key){
 if(key===JARVIS_IDENTITY.role)return {key,label:JARVIS_IDENTITY.label,level:0,kind:'recognition',nodes:[],version:1};
 const row=await db.prepare('SELECT rank_key,label,rank_level,kind,permissions_json,version FROM cp_ranks WHERE rank_key=?').bind(rankKey(key)).first();
 if(typeof row?.permissions_json==='string')return{key:row.rank_key,label:row.label,level:Number(row.rank_level),kind:row.kind,nodes:JSON.parse(row.permissions_json),version:Number(row.version)};
 return DEFAULT_RANKS.find(r=>r.key===rankKey(key))||{key:rankKey(key),label:'Unknown rank',level:0,kind:'access',nodes:[]};
}
// These aliases are administrative *roles*, not user names. No account receives access by name alone.
export const OWNER_RANKS=new Set(['org_owner_ceo','owners','official_account','web_net_admin','web_net_owner','web_network','network_admin']);
export const isOwnerRank=rank=>OWNER_RANKS.has(typeof rank==='string'?rank:rank?.key);
export const rankKey=role=>role==='player'?'user':role;
export async function accessFor(db,user){
 if(user?.role==='system_account')return {rank:'system_account',ranks:[],label:'System account',level:0,nodes:[]};
 if(!user)return null;
 const requested=[user.role,...(Array.isArray(user.ranks)?user.ranks:[])].filter(r=>typeof r==='string'&&r.length>0);
 const keys=[...new Set(requested.map(rankKey))];
 const ranks=await Promise.all(keys.map(key=>rankFor(db,key)));
 if(db.organisationAccessEnabled===true){const central=await organisationRuntimeAccess(db,user,{registry:NODES,basicRank:await rankFor(db,'user'),legacyRanks:ranks});if(central)return central;}
 const owner=ranks.some(rank=>isOwnerRank(rank.key));
 const granted=ranks.flatMap(rank=>Array.isArray(rank.nodes)?rank.nodes:[]);
 const normalized=granted.flatMap(node=>node.startsWith('cp.')? [node,'web.'+node.slice(3)]:[node]);
 const nodes=owner?Object.keys(NODES):[...new Set(normalized.filter(node=>Object.hasOwn(NODES,node)))];
 const primary=ranks[0]||await rankFor(db,'user');
 return {rank:primary.key,ranks:keys,label:primary.label,level:Math.max(0,...ranks.map(r=>r.level||0)),nodes};
}
export async function can(db,user,node){
 if(!user)return false;
 const access=await accessFor(db,user);
 if(access.nodes.includes(node))return true;
 if(node.startsWith('web.')){
  const equivalent='cp.'+node.slice(4);
  return Object.hasOwn(NODES,equivalent)&&access.nodes.includes(equivalent);
 }
 return false;
}
export async function publicUser(db,user){
 if(!user)return null;
 const access=await accessFor(db,user);
 return {username:user.username,managementModel:db.organisationAccessEnabled?'organisation-v2':'legacy',staff:!!access.organisation?.assignments.length||access.nodes.includes('cp.menu.administration')||access.nodes.includes('web.menu.administration'),rank:access.rank,ranks:access.ranks,rankLabel:access.label,rankLevel:access.level,permissions:access.nodes,...(access.organisation?{organisation:access.organisation}:{} )};
}
export async function initializeRanks(db){
 for(const rank of DEFAULT_RANKS)await db.prepare('INSERT INTO cp_ranks(rank_key,label,rank_level,kind,permissions_json,version) VALUES(?,?,?,?,?,1) ON CONFLICT(rank_key) DO UPDATE SET rank_key=excluded.rank_key').bind(rank.key,rank.label,rank.level,rank.kind,JSON.stringify(rank.nodes)).run();
 await db.prepare("UPDATE site_accounts SET role='user' WHERE role='player'").run();
}

export async function initializeBankAccess(db){const key='bank-access-v1';if(await db.prepare('SELECT setting_value FROM website_settings WHERE setting_key=?').bind(key).first())return;const statements=[];for(const rank of DEFAULT_RANKS){const stored=await rankFor(db,rank.key);const additions=['web.bank.personal.view',...(rank.nodes.includes('web.menu.staffmanual')?['web.bank.staff.view','web.bank.staff.deposit']:[]),...(['owners','corestaff','network_admin','web_net_admin'].includes(rank.key)?['web.bank.staff.manage']:[])];const nodes=[...new Set([...stored.nodes,...additions])];statements.push(db.prepare('UPDATE cp_ranks SET permissions_json=?,version=version+1 WHERE rank_key=? AND version=?').bind(JSON.stringify(nodes),rank.key,stored.version));}statements.push(db.prepare('INSERT INTO website_settings(setting_key,setting_value,updated_at) VALUES(?,?,?)').bind(key,'complete',Date.now()));await db.batch(statements);}


export async function initializeCommunityAccess(db){
 const key='community-access-v1';
 if(await db.prepare('SELECT setting_value FROM website_settings WHERE setting_key=?').bind(key).first())return;
 const statements=[];
 for(const rank of DEFAULT_RANKS){
  const stored=await rankFor(db,rank.key);
  const additions=rank.nodes.filter(node=>/^web\.(?:menu\.(?:tickets|forum|exchange|posts)|tickets\.|forum\.|exchange\.|posts\.)/.test(node));
  const nodes=[...new Set([...stored.nodes,...additions])];
  statements.push(db.prepare('UPDATE cp_ranks SET permissions_json=?,version=version+1 WHERE rank_key=?').bind(JSON.stringify(nodes),rank.key));
 }
 statements.push(db.prepare('INSERT INTO website_settings(setting_key,setting_value,updated_at) VALUES(?,?,?)').bind(key,'complete',Date.now()));
 await db.batch(statements);
}


export async function initializeQuestAccess(db){
 const key='quest-access-v1';if(await db.prepare('SELECT setting_value FROM website_settings WHERE setting_key=?').bind(key).first())return;
 const statements=[];
 for(const rank of DEFAULT_RANKS){const stored=await rankFor(db,rank.key);const additions=rank.nodes.filter(n=>n==='cp.quests.view'||n==='cp.quests.manage');const nodes=[...new Set([...stored.nodes,...additions])];statements.push(db.prepare('UPDATE cp_ranks SET permissions_json=?,version=version+1 WHERE rank_key=? AND version=?').bind(JSON.stringify(nodes),rank.key,stored.version));}
 statements.push(db.prepare('INSERT INTO website_settings(setting_key,setting_value,updated_at) VALUES(?,?,?)').bind(key,'complete',Date.now()));await db.batch(statements);
}

