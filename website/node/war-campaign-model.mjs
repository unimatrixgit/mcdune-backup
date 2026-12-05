import {WAR_MODES} from '../control-panel/public/war-exchange-policy.mjs';

export const WAR_SIDE_COLORS=Object.freeze(['#3276c9','#c64b4b','#45885b']);
export const IMPERIAL_PROVINCE_COLOR='#9855c5';
const uuid=v=>typeof v==='string'&&/^[a-f0-9]{8}(?:-[a-f0-9]{4}){3}-[a-f0-9]{12}$/i.test(v);
const reject=message=>{throw Object.assign(Error(message),{status:409});};
const clone=value=>structuredClone(value);
const homeChunk=home=>({x:Math.floor(home.position.x/16),z:Math.floor(home.position.z/16)});

// Internal server model. Callers supply an authenticated, current deed/claim
// snapshot, never browser-provided province ownership or player rosters.
export function createWarCampaign({id,mode,startsAt,endsAt,teams,provinces,coalitions=[],launchedAt=null,worldIntervention=false,forcedEmperor=false,raidEscalation=null}){
 const policy=WAR_MODES[mode];
 // Only the internal paid-raid adapter supplies this verified receipt binding.
 // Browser/native requests cannot select this mode or supply their own rosters.
 if(raidEscalation&&(mode!=='clan'||!['orderId','chainId','receiptKeyId'].every(k=>uuid(raidEscalation[k]))||Object.keys(raidEscalation).some(k=>!['orderId','chainId','receiptKeyId'].includes(k))||launchedAt!==startsAt))reject('A verified immediate raid escalation is required.');
 if(launchedAt!==null&&(!Number.isSafeInteger(launchedAt)||launchedAt<startsAt||launchedAt>=endsAt))reject('Campaign launch must be inside its agreed block.');
 if(!uuid(id)||!policy||!Number.isSafeInteger(startsAt)||startsAt<0||!raidEscalation&&startsAt%3600000!==0||endsAt!==startsAt+3600000||!Array.isArray(teams)||teams.length!==(worldIntervention&&mode==='world'?3:policy.parties)||!Array.isArray(provinces)||!provinces.length||provinces.length>500)reject('Invalid campaign snapshot.');
 const sideIds=new Set(),players=new Set();
 for(const team of teams){
  if(typeof team.id!=='string'||!/^[a-z0-9_-]{1,36}$/i.test(team.id)||sideIds.has(team.id)||typeof team.name!=='string'||!team.name.trim()||!Array.isArray(team.roster)||(!team.roster.length&&!(forcedEmperor&&mode==='universal'&&team.party?.id==='emperor'))||team.roster.length>(raidEscalation?5000:policy.playersPerSide))reject('Review campaign sides and roster limits.');
  sideIds.add(team.id);
  for(const member of team.roster){const player=member.uuid?.toLowerCase();if(!uuid(player)||players.has(player))reject('A player can belong to only one campaign side.');players.add(player);}
 }
 const identities=new Set(),homes=new Set();let imperial=0;
 for(const province of provinces){
  const home=province.homeBlock,identity=province.kind+':'+province.organisationId;
  if(!['clan','protected'].includes(province.kind)||!uuid(province.id)||typeof province.name!=='string'||!province.name.trim()||identities.has(identity)||!uuid(province.organisationId)||!sideIds.has(province.sideId)||!uuid(province.deedKeyId)||!Number.isSafeInteger(province.claimRevision)||province.claimRevision<1||!home||home.id!==province.id||home.source!=='minecraft'||!uuid(home.worldUuid)||!['x','y','z'].every(k=>Number.isSafeInteger(home.position?.[k]))||typeof province.server!=='string'||!['caladan','arrakis','kaitain','giedi-prime','sigma-draconis-iv'].includes(province.server))reject('A province requires its verified Home Block and deed.');
  const chunk=homeChunk(home),location=home.worldUuid.toLowerCase()+':'+chunk.x+':'+chunk.z;
  if(homes.has(location))reject('Two provinces cannot share one Home Block.');homes.add(location);identities.add(identity);
  if(province.imperial){imperial++;if(mode==='clan')reject('The Emperor cannot intervene in a clan war.');}
 }
 if(imperial>1||new Set(provinces.map(p=>p.id)).size!==provinces.length||teams.some(t=>!provinces.some(p=>p.sideId===t.id)))reject('Every side needs distinct registered provinces.');
 if(['universal','religious'].includes(mode)&&imperial!==1)reject('This campaign requires the protected Imperial final province.');
 const result={id,mode,startsAt,endsAt,...(launchedAt!==null?{launchedAt}:{}),revision:1,...(forcedEmperor?{forcedEmperor:true}:{}),...(raidEscalation?{raidEscalation:clone(raidEscalation)}:{}),teams:clone(teams),provinces:provinces.map(p=>({...clone(p),ownerSideId:p.sideId})),captures:[],participation:{},winnerSideId:null,imperialUnlockedAt:null};
 if(mode!=='clan')result.coalitions=clone(coalitions);
 for(const team of result.teams)for(const member of team.roster)member.uuid=member.uuid.toLowerCase();
 return result;
}

// Only an active two-side world campaign can gain an independent third side.
export function interveneWorldCampaign(campaign,{team,provinces},now=Date.now()){
 if(campaign.mode!=='world'||campaign.teams.length!==2||campaignPhase(campaign,now)!=='active')reject('Only an active two-team World War permits intervention.');
 if(team.party?.kind!=='politics'||!team.homeServer||campaign.teams.some(t=>t.homeServer===team.homeServer||t.party?.id===team.party.id||t.clanIds?.some(id=>team.clanIds?.includes(id))||t.officeKeys?.some(id=>team.officeKeys?.includes(id)))||team.roster.length!==WAR_MODES.world.playersPerSide||provinces.some(p=>p.sideId!==team.id||p.imperial))reject('Green needs an independent verified world and a full roster.');
 const checked=createWarCampaign({id:campaign.id,mode:'world',startsAt:campaign.startsAt,endsAt:campaign.endsAt,teams:[...campaign.teams,team],provinces:[...campaign.provinces,...provinces],worldIntervention:true});
 const next=clone(campaign);next.teams.push(checked.teams[2]);next.provinces.push(...checked.provinces.slice(campaign.provinces.length));next.revision++;next.intervention={sideId:team.id,joinedAt:now};return next;
}

export function imperialProvinceLocked(campaign,province){
 if(!province.imperial||!['universal','religious'].includes(campaign.mode)||campaign.imperialUnlockedAt!=null||campaign.captures.some(c=>c.provinceId===province.id))return false;
 const others=campaign.provinces.filter(p=>p.id!==province.id),owner=others[0]?.ownerSideId;
 // The Emperor is the final province of the entire map. Losing one Imperial
 // estate must not expose that finale while the other coalitions still fight.
 return !owner||owner===province.sideId||!others.every(p=>p.ownerSideId===owner);
}

export function campaignPhase(campaign,now=Date.now()){
 return campaign.cancelledAt!=null?'cancelled':campaign.winnerSideId?'completed':now<campaign.startsAt?'scheduled':now>=campaign.endsAt?'expired':'active';
}

// A trusted native capture producer must already have checked physical position,
// live player identity and interaction. Persist result + event receipt atomically.
function recordParticipant(campaign,uuid,sideId,kind,now){campaign.participation??={};if(!campaign.participation[uuid])campaign.participation[uuid]={sideId,kind,firstAt:now};}
export function recordWarCombat(campaign,{uuid:player,opponentUuid,server,worldUuid},now=Date.now()){
 if(campaignPhase(campaign,now)!=='active'||!uuid(player)||!uuid(opponentUuid)||!campaign.provinces.some(p=>p.server===server&&p.homeBlock.worldUuid===worldUuid))reject('An active native campaign world is required.');
 const side=campaign.teams.find(t=>t.roster.some(m=>m.uuid===player)),opponent=campaign.teams.find(t=>t.roster.some(m=>m.uuid===opponentUuid));if(!side||!opponent||side.id===opponent.id)reject('Opposing registered participants required.');
 const next=clone(campaign);recordParticipant(next,player,side.id,'combat',now);recordParticipant(next,opponentUuid,opponent.id,'combat',now);return next;
}
export function captureWarProvince(campaign,{eventId,playerUuid,provinceId,server,worldUuid,chunkX,chunkZ,claimRevision,expectedRevision},now=Date.now()){
 if(!uuid(eventId)||!uuid(playerUuid)||!Number.isSafeInteger(now))reject('Invalid capture receipt.');
 playerUuid=playerUuid.toLowerCase();
 const previous=campaign.captures.find(c=>c.eventId===eventId);
 if(previous){
  if(previous.playerUuid!==playerUuid||previous.provinceId!==provinceId||previous.server!==server||previous.worldUuid!==worldUuid||previous.chunkX!==chunkX||previous.chunkZ!==chunkZ||previous.claimRevision!==claimRevision)reject('Capture receipt reference conflict.');
  return {campaign,replayed:true};
 }
 if(campaignPhase(campaign,now)!=='active'||campaign.revision!==expectedRevision)reject('The campaign is not active at this revision.');
 const team=campaign.teams.find(t=>t.roster.some(p=>p.uuid===playerUuid));
 const province=campaign.provinces.find(p=>p.id===provinceId);
 if(!team||!province||province.ownerSideId===team.id||imperialProvinceLocked(campaign,province))reject('This player cannot capture that province.');
 const chunk=homeChunk(province.homeBlock);
 if(province.server!==server||province.homeBlock.worldUuid!==worldUuid||chunk.x!==chunkX||chunk.z!==chunkZ||province.claimRevision!==claimRevision)reject('The registered Home Block changed.');
 const next=clone(campaign),target=next.provinces.find(p=>p.id===provinceId);
 target.ownerSideId=team.id;next.revision++;recordParticipant(next,playerUuid,team.id,'capture',now);
 next.captures.push({eventId,playerUuid,provinceId,server,worldUuid,chunkX,chunkZ,claimRevision,sideId:team.id,capturedAt:now});
 const imperial=next.provinces.find(p=>p.imperial);if(imperial&&next.imperialUnlockedAt==null&&!imperialProvinceLocked(next,imperial))next.imperialUnlockedAt=now;
 if(next.provinces.every(p=>p.ownerSideId===team.id)){next.winnerSideId=team.id;next.completedAt=now;}
 return {campaign:next,replayed:false};
}

export function warCampaignReport(campaign,now=Date.now()){
 return {id:campaign.id,mode:campaign.mode,phase:campaignPhase(campaign,now),revision:campaign.revision,startsAt:campaign.startsAt,endsAt:campaign.endsAt,winnerSideId:campaign.winnerSideId,...(campaign.raidEscalation?{raidEscalation:clone(campaign.raidEscalation)}:{}),
  teams:campaign.teams.map((t,i)=>({id:t.id,name:t.name,color:WAR_SIDE_COLORS[i],players:t.roster.length,capacity:campaign.raidEscalation?t.roster.length:WAR_MODES[campaign.mode].playersPerSide,homeBlocks:campaign.provinces.filter(p=>p.ownerSideId===t.id).length,totalHomeBlocks:campaign.provinces.length,progressPercent:Math.round(100*campaign.provinces.filter(p=>p.ownerSideId===t.id).length/campaign.provinces.length)})),
  provinceCount:campaign.provinces.length,
  provinces:campaign.provinces.map((p,slot)=>({...p,slot})).filter(p=>!imperialProvinceLocked(campaign,p)).map(p=>({id:p.id,name:p.name,slot:p.slot,ownerSideId:p.ownerSideId,imperial:!!p.imperial,color:p.imperial&&p.ownerSideId===p.sideId?IMPERIAL_PROVINCE_COLOR:WAR_SIDE_COLORS[campaign.teams.findIndex(t=>t.id===p.ownerSideId)]}))};
}

// Results use the immutable completed campaign and its verified native evidence.
export function warParticipantResult(campaign,playerUuid){if(!campaign.winnerSideId||campaign.cancelledAt!=null)return null;const uuid=playerUuid.toLowerCase(),team=campaign.teams.find(t=>t.roster.some(p=>p.uuid===uuid));if(!team)return null;const proof=campaign.participation?.[uuid]||campaign.captures.find(c=>c.playerUuid===uuid);if(!proof||proof.sideId!==team.id)return null;const completedAt=campaign.completedAt??campaign.captures.at(-1)?.capturedAt;if(!Number.isSafeInteger(completedAt))return null;return {warId:campaign.id,sideId:team.id,winningSideId:campaign.winnerSideId,completedAt,won:team.id===campaign.winnerSideId};}
