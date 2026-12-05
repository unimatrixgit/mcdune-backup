import {guestMatches,withWarGuestIdentities} from './war-guest-identity.mjs';
import {gameAuthorized,json,validUuid} from './game-link.mjs';
import {NATIVE_SERVERS} from './native-server-scope.mjs';
import {readGameNativeState} from './game-native-state.mjs';
import {buildClanCampaignSnapshot,buildClanWarRoster,clanWarBranch,imperialClanSupport} from './war-rosters.mjs';
import {createWarCaptureService,readWarCampaignReport} from './war-campaign-store.mjs';
import {campaignPhase,warCampaignReport,recordWarCombat} from './war-campaign-model.mjs';
import {createClanWarConquests} from './war-conquests.mjs';
import {drainWarSettlements} from './war-settlement-jobs.mjs';
import {boardReadStore} from './board-deed-source.mjs';
import {buildPoliticalCampaignSnapshot,politicalTeam,currentPoliticalCampaign} from './war-political-rosters.mjs';
import {politicalConquestAuthority,settlePoliticalConquest} from './war-political-conquests.mjs';
const fail=message=>{throw Object.assign(Error(message),{status:409});};
async function charters(db){return (await db.prepare('SELECT clan_id,key_id FROM site_clan_charters ORDER BY clan_id LIMIT 501').all()).results;}
export function createClanCampaignResolver(db,{readState=()=>readGameNativeState(db)}={}){
 return async proposal=>proposal.mode==='clan'?buildClanCampaignSnapshot(await readState(),proposal.parties,await charters(db),proposal.rosters,proposal.guestTeams,proposal.allies):buildPoliticalCampaignSnapshot(await readState(),proposal,await charters(db));
}
export function createClanRosterResolver(db,{readState=()=>readGameNativeState(db)}={}){
 return async(party,mode,selection=null,proposal=null)=>{
  if(party.kind==='politics'&&mode!=='clan'&&proposal?.parties?.some(p=>p.kind===party.kind&&p.id===party.id)){
   const {team,root}=politicalTeam(await readState(),party,mode,proposal.allies||[],selection,proposal.guestTeams?.[party.kind+':'+party.id]||[],!!proposal.muster);
   return {capacity:mode==='world'?16:86,homeServer:team.homeServer,homeBlock:root.homeBlock||null,selected:team.roster.map(m=>m.uuid),candidates:[...team.roster,...team.reserves]};
  }
  if(party.kind!=='clan'||mode!=='clan')return null;
  const state=await readState(),branch=clanWarBranch(state.clans,party.id);
  if(branch[0].protected)fail('Protected official clans cannot enter clan wars.');
  const support=imperialClanSupport(state,branch[0],proposal?.allies||[]),players=buildClanWarRoster(support?[...branch,support]:branch,8,selection,proposal?.guestTeams?.[party.kind+':'+party.id]||[],!!proposal?.muster);
  return {capacity:8,homeServer:branch[0].homeServer,homeBlock:branch[0].homeBlock||null,selected:players.roster.map(m=>m.uuid),candidates:[...players.roster,...players.reserves]};
 };
}

export function currentClanCampaign(campaign,state,keys){
 if(campaign.mode!=='clan')return currentPoliticalCampaign(campaign,state,keys);
 const validPlayers=new Set();
 for(const team of campaign.teams){
  if(team.party?.kind!=='clan')fail('This campaign requires its political coalition adapter.');
  const branch=clanWarBranch(state.clans,team.party.id),ids=new Set(branch.map(c=>c.id));
  const support=team.mandates?.some(m=>m.officeKey==='emperor')?imperialClanSupport(state,branch[0],[{sideKey:'clan:'+branch[0].id,ally:{kind:'politics',id:'emperor'}}]):null;if(support&&!team.mandates.some(m=>m.keyId===support.mandate.keyId&&m.termId===support.mandate.termId&&m.ownerUuid===support.mandate.ownerUuid))fail('Imperial protection mandate changed.');const members=new Set((support?[...branch,support]:branch).flatMap(c=>(c.members||[]).map(m=>m.uuid.toLowerCase())));
  for(const member of team.roster)if(members.has(member.uuid)||guestMatches(member,branch[0].homeServer,state))validPlayers.add(member.uuid);
  for(const province of campaign.provinces.filter(p=>p.sideId===team.id)){
   const current=branch.find(c=>c.id===province.organisationId),key=keys.find(k=>k.clan_id===province.organisationId);
   if(!ids.has(province.organisationId)||!current||current.lifecycle!=='active'||current.protected||key?.key_id!==province.deedKeyId||current.ownerUuid!==province.deedOwnerUuid||current.claimRevision!==province.claimRevision||current.homeServer!==province.server||current.homeBlock?.source!=='minecraft'||JSON.stringify(current.homeBlock)!==JSON.stringify(province.homeBlock))fail('A campaign deed, membership or Home Block changed.');
  }
 }
 return validPlayers;
}

export function createClanWarSettlementAdapter(db,store,keys,{clock=Date.now}={}){
 return createClanWarConquests(db,keys,{clock,settlePolitical:settlePoliticalConquest,readWinningCampaign:async id=>{const row=await store.first('SELECT snapshot_json FROM jarvis_war_campaigns WHERE id=?',[id]);return row?JSON.parse(row.snapshot_json):null;},verifySnapshot:async(tx,campaign)=>{
  for(const term of campaign.teams.flatMap(t=>(t.mandates||[]).map(m=>m.termId)).sort())await tx.first('SELECT id FROM political_office_terms WHERE id=? FOR UPDATE',[term]);
  for(const clan of [...new Set(campaign.teams.flatMap(t=>(t.clanDeeds||[]).map(c=>c.id)))].sort())await tx.first('SELECT id FROM site_clans WHERE id=? FOR UPDATE',[clan]);
  const reader=boardReadStore(tx,db);reader.readSnapshot=undefined;
  const state=await readGameNativeState(reader,{clock}),deeds=await tx.query('SELECT clan_id,key_id FROM site_clan_charters ORDER BY clan_id LIMIT 501');currentClanCampaign(campaign,await withWarGuestIdentities(reader,state,campaign),deeds);
  if(campaign.mode!=='clan')return politicalConquestAuthority(tx,campaign,state);
  const winner=await tx.first('SELECT owner_id FROM site_clans WHERE id=? AND active=1 FOR UPDATE',[campaign.winnerSideId]);if(!winner)fail('Winning clan deed unavailable.');
  return {winnerId:campaign.winnerSideId,winnerOwnerId:winner.owner_id,loserIds:campaign.teams.filter(t=>t.id!==campaign.winnerSideId).map(t=>t.id)};
 }});
}

export function createGameWarAPI(db,store,settings,{clock=Date.now,readState=()=>readGameNativeState(db),readCharters=()=>charters(db),settle=null}={}){
 return async request=>{
  if(request.method!=='POST')return json({message:'Method not allowed'},405);
  if(!gameAuthorized(request,settings))return json({message:'Unauthorized'},401);
  if(new URL(request.url).search||!/^application\/json(?:;|$)/i.test(request.headers.get('content-type')||''))return json({message:'Invalid request'},400);
  const raw=await request.text();if(raw.length>4096)return json({message:'Invalid request'},400);
  let input;try{input=JSON.parse(raw);}catch{return json({message:'Invalid JSON'},400);}
  if(!input||!['read','capture','participate','medal-read','medal-ack'].includes(input.action)||!NATIVE_SERVERS.includes(input.server))return json({message:'Invalid war request'},400);
  const fields=input.action==='read'?['action','server']:input.action==='medal-read'?['action','server','uuid']:input.action==='medal-ack'?['action','server','uuid','keyId']:input.action==='participate'?['action','server','campaignId','eventId','uuid','opponentUuid','worldUuid']:['action','server','campaignId','eventId','uuid','provinceId','claimRevision','expectedRevision','worldUuid','position'];
  if(Object.keys(input).some(k=>!fields.includes(k)))return json({message:'Invalid war fields'},400);
  if(!store||settings.WAR_BRIDGE_ENABLED!=='true')return input.action==='read'?json({ok:true,observedAt:clock(),campaigns:[]}):json({message:'War deployment is not enabled.'},503);
  try{
   if(input.action==='read'){
    if(settle)await drainWarSettlements(store,settle,{clock});
    if(input.server==='lobby')return json({ok:true,observedAt:clock(),campaigns:[]});
    const rows=await store.query('SELECT * FROM jarvis_war_campaigns WHERE starts_at<=? AND ends_at>? ORDER BY starts_at,id LIMIT 501',[clock(),clock()]);if(rows.length>500)fail('Narrow the campaign register.');
    if(!rows.length)return json({ok:true,observedAt:clock(),campaigns:[]});
    const state=await readState(),keys=await readCharters(),campaigns=[];
    for(const row of rows){
     const campaign=JSON.parse(row.snapshot_json);if(campaignPhase(campaign,clock())!=='active')continue;
     try{const players=currentClanCampaign(campaign,await withWarGuestIdentities(db,state,campaign),keys);campaigns.push({id:campaign.id,...(campaign.raidEscalation?{raidEscalation:campaign.raidEscalation}:{}),endsAt:campaign.endsAt,leaseUntil:Math.min(clock()+45000,campaign.endsAt),teams:campaign.teams.map(t=>({id:t.id,roster:t.roster.filter(p=>players.has(p.uuid))})),provinces:campaign.provinces,report:warCampaignReport(campaign,clock())});}catch(error){if(!error.status)throw error;}
    }
    return json({ok:true,observedAt:clock(),campaigns});
   }
   if(['medal-read','medal-ack'].includes(input.action)){
    if(input.server==='lobby'||!validUuid(input.uuid)||input.action==='medal-ack'&&!validUuid(input.keyId))return json({message:'Invalid medal receipt'},400);
    if(input.action==='medal-read'){const rows=await db.query('SELECT key_id,level_xp FROM jarvis_war_medals WHERE player_uuid=? AND level_delivered_at IS NULL ORDER BY created_at,key_id LIMIT 5',[input.uuid]);return json({ok:true,medals:rows.map(row=>({keyId:row.key_id,xp:Number(row.level_xp)}))});}
    return await db.transaction(async tx=>{const row=await tx.first('SELECT * FROM jarvis_war_medals WHERE key_id=? AND player_uuid=? FOR UPDATE',[input.keyId,input.uuid]);if(!row)fail('Medal receipt unavailable.');if(row.level_delivered_at==null)await tx.query('UPDATE jarvis_war_medals SET level_delivered_at=? WHERE key_id=?',[clock(),input.keyId]);return json({ok:true});});
   }
   if(input.action==='participate'){
    if(input.server==='lobby'||!['campaignId','eventId','uuid','opponentUuid','worldUuid'].every(k=>validUuid(input[k])))return json({message:'Invalid participation receipt'},400);
    const state=await readState(),keys=await readCharters();await store.transaction(async tx=>{const row=await tx.first('SELECT * FROM jarvis_war_campaigns WHERE id=? FOR UPDATE',[input.campaignId]);if(!row)fail('Campaign unavailable.');const campaign=JSON.parse(row.snapshot_json),players=currentClanCampaign(campaign,await withWarGuestIdentities(db,state,campaign),keys);if(!players.has(input.uuid)||!players.has(input.opponentUuid))fail('Current registered participants required.');const next=recordWarCombat(campaign,input,clock());if(JSON.stringify(next.participation)!==JSON.stringify(campaign.participation))await tx.query('UPDATE jarvis_war_campaigns SET snapshot_json=?,revision=?,updated_at=? WHERE id=?',[JSON.stringify(next),next.revision,clock(),campaign.id]);});return json({ok:true});
   }
   if(input.server==='lobby'||!['campaignId','eventId','uuid','provinceId','worldUuid'].every(k=>validUuid(input[k]))||!Number.isSafeInteger(input.claimRevision)||!Number.isSafeInteger(input.expectedRevision)||!input.position||Object.keys(input.position).some(k=>!['x','y','z'].includes(k))||!['x','y','z'].every(k=>Number.isFinite(input.position[k])&&Math.abs(input.position[k])<30000001))return json({message:'Invalid capture receipt'},400);
   const state=await readState(),keys=await readCharters();let receipt;
   const capture=createWarCaptureService(store,{clock,verifyCapture:async campaign=>{
    const players=currentClanCampaign(campaign,await withWarGuestIdentities(db,state,campaign),keys),province=campaign.provinces.find(p=>p.id===input.provinceId);
    if(!players.has(input.uuid)||!province||province.server!==input.server||province.homeBlock.worldUuid!==input.worldUuid)return false;
    const p=province.homeBlock.position;if(Math.hypot(input.position.x-p.x,input.position.y-p.y,input.position.z-p.z)>6)return false;
    return true;
   }});
   // Derive the target chunk from the registered Home Block, not client fields.
   const row=await store.first('SELECT snapshot_json FROM jarvis_war_campaigns WHERE id=?',[input.campaignId]);if(!row)fail('Campaign unavailable.');
   const home=JSON.parse(row.snapshot_json).provinces.find(p=>p.id===input.provinceId)?.homeBlock;if(!home)fail('Province unavailable.');
   receipt={eventId:input.eventId,playerUuid:input.uuid,provinceId:input.provinceId,server:input.server,worldUuid:input.worldUuid,chunkX:Math.floor(home.position.x/16),chunkZ:Math.floor(home.position.z/16),claimRevision:input.claimRevision,expectedRevision:input.expectedRevision};
   const result=await capture(input.campaignId,receipt);if(settle)await drainWarSettlements(store,settle,{clock});
   return json({ok:true,...result,report:await readWarCampaignReport(store,input.campaignId,clock())});
  }catch(error){return json({message:error.status?error.message:'War verification is temporarily unavailable.'},error.status||503);}
 };
}
