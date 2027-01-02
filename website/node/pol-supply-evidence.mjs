import {starterIdentity} from './starter-kit-native-design.mjs';
import {meatTurninEvent} from './fremen-meat-turnin.mjs';
export const supplyRequest=(accountId,seasonId,definitionId)=>starterIdentity('pol-supply:'+accountId+':'+seasonId+':'+definitionId);
export const supplyEvent=(kind,requestId)=>meatTurninEvent(kind,requestId);
export async function verifiedSupplyRequest(db,accountId,seasonId,task,eventId){
 if(task.faction){const current=await db.query('SELECT c.faction FROM site_character_choices c JOIN site_game_links l ON l.user_id=c.user_id AND l.minecraft_uuid=c.minecraft_uuid WHERE c.user_id=?',[accountId]);if(current.length!==1||current[0].faction!==task.faction)return false;}
 const rows=await db.query('SELECT definition_id FROM jarvis_pol_quest_states WHERE account_id=? AND season_id=? AND definition_id=?',[accountId,seasonId,task.id]);
 return rows.length===1&&supplyEvent(task.kind,supplyRequest(accountId,seasonId,task.id))===eventId.toLowerCase();
}
