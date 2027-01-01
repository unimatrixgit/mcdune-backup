import {clanDeedAuthority} from '../node/clan-deeds.mjs';
import {identity} from '../node/auth.mjs';
import {accessFor} from '../node/permissions.mjs';
import {readClaimRegistry} from '../node/claim-registry.mjs';
import {worldGuardChunkCount} from '../node/claim-worldguard.mjs';
import {claimTariffs,claimMoney} from './public/cp-v2/cp-v2-claim-tariffs.mjs';
const uuid=value=>typeof value==='string'&&/^[a-f0-9]{8}(?:-[a-f0-9]{4}){3}-[a-f0-9]{12}$/i.test(value);
const json=(data,status=200)=>Response.json(data,{status,headers:{'Cache-Control':'private, no-store',Vary:'Cookie'}});
// Bridge/read-model contract. No region or bank mutation is performed by this API.
export function projectClaimRegistry(clan,record,{kind=clan.institution_key?'protected':'clan'}={}){
 if(!record)return {state:'not_connected',tier:null,capacity:null,usedChunks:null,availableChunks:null,monthlyUpkeep:null,homeBlock:null,estates:[]};
 const tier=claimTariffs(kind).find(t=>t.code===record.tier);
 if(!tier||record.organisationId!==clan.id||!Number.isSafeInteger(record.usedChunks)||record.usedChunks<0||record.usedChunks>tier.chunks||!Array.isArray(record.estates))throw Error('Claim registry snapshot is inconsistent.');
 const home=record.homeBlock;
 if(home&&(!uuid(home.id)||!uuid(home.worldUuid)||typeof home.worldName!=='string'||!['x','y','z'].every(k=>Number.isSafeInteger(home.position?.[k]))))throw Error('Home Block snapshot is inconsistent.');
 const seen=new Set();const estates=record.estates.map(e=>{
  if(!uuid(e.id)||typeof e.name!=='string'||typeof e.worldName!=='string'||!Number.isSafeInteger(e.chunks)||e.chunks<1||!['active','pending','suspended'].includes(e.state))throw Error('Estate snapshot is inconsistent.');
  if(seen.has(e.id))throw Error('Duplicate claim estate.');seen.add(e.id);
  if(e.worldguard&&worldGuardChunkCount(e.worldguard)!==e.chunks)throw Error('WorldGuard geometry and claim count differ.');
  return {id:e.id,name:e.name,worldName:e.worldName,chunks:e.chunks,state:e.state};
 });
 if(estates.reduce((sum,e)=>sum+e.chunks,0)!==record.usedChunks)throw Error('Claim counts do not match the registered estates.');
 return {state:'connected',tier:tier.code,capacity:tier.chunks,usedChunks:record.usedChunks,availableChunks:tier.chunks-record.usedChunks,monthlyUpkeep:claimMoney(tier.upkeepMinor),homeBlock:home?{id:home.id,worldUuid:home.worldUuid,worldName:home.worldName,position:{x:home.position.x,y:home.position.y,z:home.position.z}}:null,estates};
}
export function createClaimOverview(db,settings={},deps={}){
 const authenticate=deps.authenticate||(request=>identity(request,db)),access=deps.access||(user=>accessFor(db,user));
 const authority=deps.organisationAuthority||(async()=>({canView:false}));
 return async request=>{
  const url=new URL(request.url);if(url.pathname!=='/api/v1/claims/overview')return json({message:'Not found.'},404);
  if(request.method!=='GET')return json({message:'Method not allowed.'},405);
  const ids=url.searchParams.getAll('clanId');if([...url.searchParams.keys()].some(k=>k!=='clanId')||ids.length>1||ids.length===1&&!uuid(ids[0]))return json({message:'Choose a valid clan.'},400);
  const user=await authenticate(request);if(!user)return json({message:'Sign in to view claims.'},401);
  if(!(await access(user)).nodes.includes('web.menu.game'))return json({message:'Game access is required.'},403);
  const clan=ids.length?await db.prepare('SELECT c.id,c.name,c.tag,c.home_world,m.clan_role,i.institution_key FROM site_clans c LEFT JOIN site_clan_members m ON m.clan_id=c.id AND m.user_id=? LEFT JOIN site_clan_institutions i ON i.clan_id=c.id WHERE c.active=1 AND c.id=?').bind(user.id,ids[0]).first():await db.prepare('SELECT c.id,c.name,c.tag,c.home_world,m.clan_role,i.institution_key FROM site_clans c JOIN site_clan_members m ON m.clan_id=c.id LEFT JOIN site_clan_institutions i ON i.clan_id=c.id WHERE c.active=1 AND m.user_id=?').bind(user.id).first();
  if(!clan||!clan.clan_role&&!(await authority(user,clan.id)).canView)return json({message:'Clan claims are unavailable or access is restricted.'},404);
  let claims,subhouses={state:'not_connected',items:[]};
  try{let record=await (deps.readRegistry||((id)=>readClaimRegistry(db,'clan',id)))(clan.id);if(record&&deps.readEntitlement){const entitlement=await deps.readEntitlement(clan.id);if(entitlement)record={...record,tier:entitlement.tier};}claims=projectClaimRegistry(clan,record);}catch{claims={...projectClaimRegistry(clan,null),state:'unavailable'};}
  // A relation provider supplies candidates, but each daughter is independently
  // authorised. A URL or claimed mother id never grants access on its own.
  if(deps.readSubhouses){try{const candidates=await deps.readSubhouses(clan.id),items=[];if(!Array.isArray(candidates)||candidates.length>500)throw Error('Invalid subhouse directory.');const seen=new Set();for(const child of candidates){if(!uuid(child.id)||child.id===clan.id||seen.has(child.id)||typeof child.name!=='string'||!(await authority(user,child.id)).canView)continue;seen.add(child.id);items.push({id:child.id,name:child.name});}subhouses={state:'connected',items};}catch{subhouses={state:'unavailable',items:[]};}}
  return json({clan:{id:clan.id,name:clan.name,tag:clan.tag,homeWorld:clan.home_world,protected:!!clan.institution_key},claims,subhouses,canUpgrade:clan.clan_role==='owner'||db.clanDeedsEnabled&&(await clanDeedAuthority(db,user.id,clan.id)).canManage,simulation:false});
 };
}
