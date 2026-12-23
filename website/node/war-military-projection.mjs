import {createHash} from 'node:crypto';
import {PUBLIC_OFFICES} from './public-government.mjs';
import {entityId,HOUSES} from './postbank-authority.mjs';
const names={emperor:['Sardaukar','SAR'],atreides:['Atreides Household Guard','ATG'],harkonnen:['Harkonnen Iron Legion','HIL'],corrino:['Corrino Royal Guard','CRG'],ordos:['Ordos Shadow Guard','OSG'],fremen:['Fedaykin','FED'],veiled_concord:['Bene Gesserit','BGS'],muad_dib:['Qizarate','QIZ'],spacing_guild:['Spacing Guild','GLD'],clan_delegate:['Landsraad','LAN'],arrakis:['Council of Naibs','NAI']};
const worlds={emperor:'kaitain',atreides:'caladan',harkonnen:'giedi-prime',corrino:'kaitain',ordos:'sigma-draconis-iv',fremen:'arrakis',muad_dib:'arrakis',arrakis:'arrakis'};
const uuid=v=>typeof v==='string'&&/^[a-f0-9]{8}(?:-[a-f0-9]{4}){3}-[a-f0-9]{12}$/i.test(v);
export function militaryClanId(key){
 if(!PUBLIC_OFFICES.some(o=>o.key===key))throw TypeError('Unknown political military counterpart');
 const h=createHash('sha256').update('dunerealms:milclan:'+key).digest('hex');return h.slice(0,8)+'-'+h.slice(8,12)+'-4'+h.slice(13,16)+'-a'+h.slice(17,20)+'-'+h.slice(20,32);
}
export function politicalBankReference(key){
 if(key==='emperor')return {kind:'office',key:'emperor',entityId:entityId('office','emperor')};
 if(Object.hasOwn(HOUSES,key))return {kind:'office',key:'leader:'+key,entityId:entityId('office','leader:'+key)};
 return null; // Do not invent an account for an office with no bank source.
}
export function projectMilitaryClans(state){
 const next=structuredClone(state),byOffice=new Map(),ids=new Set(next.clans.map(c=>c.id));
 for(const office of next.offices){
  const definition=PUBLIC_OFFICES.find(o=>o.key===office.officeKey);if(!definition||office.lifecycle!=='active'||!uuid(office.source?.keyId))continue;
  if(office.militaryReview){next.review??=[];next.review.push({kind:'clan',id:militaryClanId(office.officeKey)});continue;}
  const id=militaryClanId(office.officeKey);if(ids.has(id))throw Error('Military projection identity collision');ids.add(id);byOffice.set(office.officeKey,id);
  const [name,tag]=names[office.officeKey],members=office.members||[];
  if(members.some(m=>!uuid(m.uuid)))throw Error('Military membership requires verified game identities');
  const record={id,name,tag,description:'Political military counterpart · '+office.name,lifecycle:'active',protected:true,hidden:false,version:office.source.version||1,parent:null,
   // MF supports one primary faction. Keep original clan membership and use
   // liege/vassal edges for the military supermother; never duplicate players.
   members:[],militaryMembers:members,managers:office.leader?[office.leader]:[],ownerUuid:office.leader?.uuid||null,
   homeServer:office.homeServer||worlds[office.officeKey]||null,homeBlock:office.homeBlock||null,homeProjection:'shared-political',claimRevision:office.claimRevision||0,claimedChunks:[],usedChunks:0,claimTier:office.claimTier||null,motd:office.motd,
   artwork:definition.art,bank:politicalBankReference(office.officeKey),politicalOfficeId:office.id,officeKey:office.officeKey,
   source:{kind:'military-office-deed',keyId:office.source.keyId,termId:office.source.termId||null,officeKey:office.officeKey}};
  record.fingerprint=createHash('sha256').update(JSON.stringify(record)).digest('hex');next.clans.push(record);
 }
 for(const clan of next.clans)if(clan.parent?.kind==='politics'&&byOffice.has(clan.parent.id))clan.parent={...clan.parent,kind:'clan',id:byOffice.get(clan.parent.id),sourceOfficeKey:clan.parent.id};
 return next;
}
