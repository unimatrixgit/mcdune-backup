import {createPOLCargoMissions} from './pol-cargo-missions.mjs';
import {createPOLCoopCargo} from './pol-coop-cargo.mjs';
import {polCargoTask,POL_CARGO_DESTINATIONS} from '../control-panel/public/cp-v2/cp-v2-pol-cargo-policy.mjs';
// One native inventory/route protocol, with solo and two-party mission bindings.
export function createPOLCargoService(db,bank,keys,options={}){
 const solo=createPOLCargoMissions(db,bank,keys,options),coop=createPOLCoopCargo(db,bank,keys,options);
 return Object.freeze({initialContact:async(actor,id,uuid)=>{const task=polCargoTask(id),paired=coop.match(id);if(!task&&!paired)return null;const rows=await db.query('SELECT faction FROM site_character_choices WHERE user_id=? AND minecraft_uuid=?',[actor.id,uuid.toLowerCase()]);if(rows.length!==1||!Object.hasOwn(POL_CARGO_DESTINATIONS,rows[0].faction)||task?.fixedFaction&&task.fixedFaction!==rows[0].faction||paired&&!await coop.eligibleInitial(actor,id))return null;return{stage:"accept",role:"edric",server:"lobby"};},presentation:(actor,q,uuid)=>coop.match(q.id)?coop.presentation(actor,q):solo.presentation(actor,q,uuid),prepare:(actor,input,q)=>coop.match(q.id)?coop.prepare(actor,input,q):solo.prepare(actor,input,q),partner:(actor,input,q)=>coop.partner(actor,input,q),record:async input=>await coop.ownsReceipt(input)?coop.record(input):solo.record(input)});
}
