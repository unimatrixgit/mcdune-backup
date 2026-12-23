import {validUuid} from './game-link.mjs';
import {tradeWorld} from '../control-panel/public/world-trade-policy.mjs';
const exact=(v,keys)=>v&&typeof v==='object'&&!Array.isArray(v)&&Object.keys(v).sort().join(',')===[...keys].sort().join(',');
const ref=v=>exact(v,['kind','id'])&&['clan','company'].includes(v.kind)&&validUuid(v.id);
const position=v=>exact(v,['x','y','z'])&&Object.values(v).every(Number.isFinite)&&Math.abs(v.x)<=29999980&&Math.abs(v.z)<=29999980&&v.y>=-64&&v.y<=320;
export function validOwnedSmugglerRequest(b){
 const fields={home_list:['origin','sourceWorld','sourceLocation'],home_quote:['origin','sourceWorld','sourceLocation','target'],home_board:['origin','sourceWorld','sourceLocation','target','requestId','keyId','version','fareMinor','confirmed','originHomeBlockId','originRevision','targetHomeBlockId','targetRevision'],home_arrive:['server'],home_ready:['server','requestId'],home_delivered:['server','requestId','arrivedAt','arrival']}[b?.action];
 if(!fields||!exact(b,['action','uuid',...fields])||!validUuid(b.uuid))return false;
 if(fields.includes('origin')&&(!ref(b.origin)||tradeWorld(b.sourceWorld)!==b.sourceWorld||!exact(b.sourceLocation,['worldUuid','position','observedAt'])||!validUuid(b.sourceLocation.worldUuid)||!position(b.sourceLocation.position)||!Number.isSafeInteger(b.sourceLocation.observedAt)))return false;
 if(fields.includes('target')&&!ref(b.target)||fields.includes('server')&&(!tradeWorld(b.server)||tradeWorld(b.server)!==b.server||b.server==='lobby')||fields.includes('requestId')&&!validUuid(b.requestId))return false;
 if(b.action==='home_board'&&(!validUuid(b.keyId)||!validUuid(b.originHomeBlockId)||!validUuid(b.targetHomeBlockId)||![b.version,b.originRevision,b.targetRevision,b.fareMinor].every(n=>Number.isSafeInteger(n)&&n>0)||b.fareMinor>100000000||b.confirmed!==true))return false;
 if(b.action==='home_delivered'&&(!Number.isSafeInteger(b.arrivedAt)||!exact(b.arrival,['worldUuid','position'])||!validUuid(b.arrival.worldUuid)||!position(b.arrival.position)))return false;
 return true;
}
