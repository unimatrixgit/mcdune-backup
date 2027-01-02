import {identity} from './auth.mjs';
import {accessFor} from './permissions.mjs';
import {PUBLIC_OFFICES} from './public-government.mjs';
import {politicalOfficeId} from './political-office-charters.mjs';
import {STAFF_OFFICE_ACCOUNT_ID} from './organisation-keys.mjs';
import {readClaimRegistry,webClanClaimSnapshot} from './claim-registry.mjs';
import {PostbankClaimProducts} from './postbank-claim-products.mjs';
import {entityId} from './postbank-authority.mjs';
import {BankError} from './postbank-service.mjs';
import {projectClaimRegistry} from '../control-panel/claim-overview.mjs';
import {createClaimUpgrades} from '../control-panel/claim-upgrades.mjs';
import {CLAN_HOMEWORLDS} from '../control-panel/clans.mjs';
const uuid=v=>typeof v==='string'&&/^[a-f0-9]{8}(?:-[a-f0-9]{4}){3}-[a-f0-9]{12}$/i.test(v);
const politicalWorld={atreides:'kaladam',harkonnen:'giedermark',corrino:'kaiterhof',ordos:'sigmadraken_iv',fremen:'arrakduin'};
const query=async(db,sql,args=[])=>db.prepare(sql).bind(...args).all();
function reader(tx){return{prepare(sql){let args=[];return{bind(...values){args=values;return this;},first:()=>tx.first(sql,args),all:async()=>({results:await tx.query(sql,args)})};}};}
export function createProtectedClaims(db,bank,authority,settings={},deps={}){
 const clock=deps.clock||Date.now,authenticate=deps.authenticate||(r=>identity(r,db)),access=deps.access||(u=>accessFor(db,u));
 async function owner(user,id,store=db){
  const office=PUBLIC_OFFICES.find(o=>politicalOfficeId(o.key)===id);if(!office)throw new BankError('Choose a valid political House.',404);
  const now=clock(),kinds=office.kind==='bene'?['bene','house']:office.kind==='guild'?['guild','court']:[office.kind];
  const {results:terms}=await query(store,"SELECT t.user_id,t.kind FROM political_office_terms t JOIN site_accounts a ON a.id=t.user_id AND a.password_hash NOT LIKE '!%' WHERE t.faction=? AND t.office=? AND t.outcome='winner' AND t.starts_at<=? AND t.expires_at>?",[office.faction,office.office,now,now]);
  const valid=terms.filter(t=>kinds.includes(t.kind));if(valid.length!==1||valid[0].user_id!==user.id)throw new BankError('A current unambiguous office deed is required.',403);
  const charter=await store.prepare("SELECT c.organisation_id FROM political_office_charters c JOIN organisation_keys k ON k.id=c.staff_key_id WHERE c.office_key=? AND c.organisation_id=? AND c.charter_kind='royal' AND k.account_id=? AND k.key_type='staff-office-royal' AND k.scope_id=? AND k.target_id=c.organisation_id AND k.used_at IS NOT NULL AND k.revoked_at IS NULL AND (k.expires_at IS NULL OR k.expires_at>?)").bind(office.key,id,STAFF_OFFICE_ACCOUNT_ID,'office:'+office.key,now).first();
  if(!charter)throw new BankError('The protected Royal staff charter requires verification.',409);
  const link=await store.prepare('SELECT minecraft_uuid FROM site_game_links WHERE user_id=?').bind(user.id).first();if(!uuid(link?.minecraft_uuid))throw new BankError('Link Minecraft before managing the office Home Block.',409);
  return{id,name:office.scope,office,owner_id:user.id,owner_uuid:link.minecraft_uuid};
 }
 const funding=async(_db,subject)=>{const o=subject.office,key=o.office==='emperor'?'emperor':['house_leader','reverent_mother'].includes(o.office)?'leader:'+o.faction:null;if(!key)throw new BankError('This office has no configured civic claim account.',409);return{kind:'office',entityId:entityId('office',key),name:subject.name+' civic account',accountTypes:['107'],claimsOnly:false};};
 const products=bank?new PostbankClaimProducts(db,bank,authority,{clock,domain:{kind:'protected',owner,resolveFunding:funding},readCharter:async()=> 'royal'}):null;
 const reply=(data,status=200)=>Response.json(data,{status,headers:{'Cache-Control':'private, no-store',Vary:'Cookie'}});
 const handle=mode=>async request=>{
  if(request.method!==(mode==='overview'?'GET':'POST'))return reply({message:'Method not allowed.'},405);
  const user=await authenticate(request);if(!user)return reply({message:'Sign in to open protected House claims.'},401);if(!(await access(user)).nodes.includes('web.menu.game'))return reply({message:'Game access required.'},403);
  try{const url=new URL(request.url);
   if(mode==='overview'){
    const ids=url.searchParams.getAll('protectedId');if(ids.length!==1||[...url.searchParams.keys()].some(k=>k!=='protectedId')||!uuid(ids[0]))throw new BankError('Choose a valid political House.');
    const subject=await owner(user,ids[0]);let record=await readClaimRegistry(db,'protected',subject.id);if(record&&!products)throw new BankError('The civic claim treasury is unavailable.',503);if(record){const entitlement=await products.entitlement(subject.id);if(entitlement)record={...record,tier:entitlement.tier};}
    return reply({organisation:{id:subject.id,name:subject.name},claims:projectClaimRegistry(subject,record,{kind:'protected'}),canUpgrade:!!record&&!!products,canRegisterHome:!record,worlds:CLAN_HOMEWORLDS.filter(w=>!politicalWorld[subject.office.faction]||w.key===politicalWorld[subject.office.faction]).map(({key,name})=>({key,name})),subhouses:{state:'connected',items:[]},simulation:false});
   }
   if(url.search||request.headers.get('origin')!==new URL(settings.CP_ORIGIN||'https://cp.dunerealms.com').origin)throw new BankError('Origin rejected.',403);
   if(!/^application\/json(?:\s*;|$)/i.test(request.headers.get('content-type')||''))throw new BankError('JSON required.',415);
   const raw=await request.text();if(raw.length>2048)throw new BankError('Request too large.',413);let input;try{input=JSON.parse(raw);}catch{throw new BankError('Invalid Home Block instruction.');}
   if(!input||Object.keys(input).some(k=>!['protectedId','worldKey','requestId','confirmed'].includes(k))||!uuid(input.protectedId)||!uuid(input.requestId)||input.confirmed!==true||!CLAN_HOMEWORLDS.some(w=>w.key===input.worldKey))throw new BankError('Choose and confirm the office homeworld.');
   const fresh=await authenticate(request);if(fresh?.id!==user.id||!(await access(fresh)).nodes.includes('web.menu.game'))throw new BankError('Your session changed.',403);
   return await db.transaction(async tx=>{
    await tx.first('SELECT organisation_id FROM political_office_charters WHERE organisation_id=? FOR UPDATE',[input.protectedId]);
    const subject=await owner(fresh,input.protectedId,reader(tx));if(politicalWorld[subject.office.faction]&&politicalWorld[subject.office.faction]!==input.worldKey)throw new BankError('Claims must stay on the political House homeworld.',409);
    const prior=await tx.first('SELECT actor_id,action,details FROM account_audit WHERE id=?',[input.requestId]),details=JSON.stringify({protectedId:input.protectedId,worldKey:input.worldKey});if(prior&&(prior.actor_id!==user.id||prior.action!=='protected-home-block'||prior.details!==details))throw new BankError('Instruction reference already used.',409);
    const old=await tx.first("SELECT snapshot_json FROM site_claim_registry WHERE organisation_kind='protected' AND organisation_id=? FOR UPDATE",[subject.id]);if(old){if(JSON.parse(old.snapshot_json).homeBlock?.worldName!==CLAN_HOMEWORLDS.find(w=>w.key===input.worldKey).name)throw new BankError('The office Home Block already defines another homeworld.',409);return reply({ok:true,replayed:true});}if(prior)throw new BankError('The historic Home Block instruction requires review.',409);
    const snapshot=webClanClaimSnapshot({...subject,home_world:input.worldKey,member_uuids:[subject.owner_uuid]},{kind:'protected'});
    await tx.query("INSERT INTO site_claim_registry(organisation_kind,organisation_id,snapshot_json,revision,updated_at) VALUES('protected',?,?,1,?)",[subject.id,JSON.stringify(snapshot),clock()]);
    await tx.query('INSERT INTO account_audit(id,actor_id,action,details,created_at) VALUES(?,?,?,?,?)',[input.requestId,user.id,'protected-home-block',details,clock()]);return reply({ok:true,replayed:false},201);
   });
  }catch(error){return reply({message:error.status?error.message:'Protected claims could not be verified.'},error.status||503);}
 };
 return{products,overview:handle('overview'),homeBlock:handle('home-block'),upgrades:createClaimUpgrades(db,products,settings,{authenticate,access,idField:'protectedId',path:'/api/v1/protected-claims/upgrades'})};
}
