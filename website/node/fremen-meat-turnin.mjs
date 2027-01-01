import {createHash} from 'node:crypto';
import {starterIdentity} from './starter-kit-native-design.mjs';
import {FREMEN_TURNIN_TRACKS} from '../control-panel/public/cp-v2/cp-v2-fremen-husbandry.mjs';
export const meatTurninRequest=(accountId,definitionId)=>starterIdentity('fremen-meat:'+accountId+':'+definitionId);
export function meatTurninEvent(kind,requestId){const bytes=createHash('md5').update(kind+':'+requestId,'utf8').digest();bytes[6]=(bytes[6]&15)|48;bytes[8]=(bytes[8]&63)|128;const h=bytes.toString('hex');return `${h.slice(0,8)}-${h.slice(8,12)}-${h.slice(12,16)}-${h.slice(16,20)}-${h.slice(20)}`;}
export const meatTurninForMetric=metric=>FREMEN_TURNIN_TRACKS.find(t=>t.metric===metric)||null;
export async function verifiedMeatTurninRequest(db,accountId,seasonId,track,eventId){
 const rows=await db.query('SELECT definition_id FROM jarvis_pol_quest_states WHERE account_id=? AND season_id=? AND definition_id LIKE ?',[accountId,seasonId,'RPT-'+track.key+'-'+accountId.toLowerCase()+'-%']);
 return rows.some(r=>meatTurninEvent(track.kind,meatTurninRequest(accountId,r.definition_id))===eventId.toLowerCase());
}
