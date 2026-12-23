import {verifiedExchangePurchases} from './bank-quest-activities.mjs';
import {createPOLActivityEvents} from './pol-activity-events.mjs';
import {starterIdentity} from './starter-kit-native-design.mjs';

// Reuses the same posted Exchange payment proof as the existing personal quest.
// Only a purchase after accepting the named Ordos mission is eligible.
export async function collectPOLAcquisition(central,bank,keys,actor,{clock=Date.now}={}){
 if(!bank||!keys)return;const now=clock();const rows=await central.query("SELECT s.started_at,s.key_id,s.season_id,l.minecraft_uuid FROM jarvis_pol_quest_states s JOIN organisation_keys k ON k.id=s.key_id AND k.account_id=s.account_id AND k.revoked_at IS NULL AND k.used_at IS NULL JOIN site_game_links l ON l.user_id=s.account_id JOIN site_character_choices c ON c.user_id=s.account_id AND c.minecraft_uuid=l.minecraft_uuid AND c.faction='ordos' JOIN jarvis_pol_progression_seasons season ON season.season_id=s.season_id AND season.state='active' AND season.starts_at<=? AND season.ends_at>? WHERE s.account_id=? AND s.definition_id='POL-ORDOS-03' AND s.state='active'",[now,now,actor.id]);if(rows.length!==1)return;const quest=rows[0];
 const candidates=await bank.query(verifiedExchangePurchases+' ORDER BY o.posted_at,o.id LIMIT 1',[actor.id,actor.id,Number(quest.started_at),now+1]);if(candidates.length!==1)return;const order=candidates[0],eventId=starterIdentity('pol-ordos-acquisition:'+quest.key_id+':'+order.id),producer=Object.freeze({source:'posted-exchange-mission'});
 const events=createPOLActivityEvents(central,keys,{clock,authorizeProducer:async(source,input)=>source===producer&&input.metric==='pol-settled-acquisition'&&input.eventId===eventId&&input.reference==='bank-exchange:'+order.id});await events.record(producer,{eventId,accountId:actor.id,minecraftUuid:quest.minecraft_uuid.toLowerCase(),seasonId:quest.season_id,metric:'pol-settled-acquisition',quantity:1,occurredAt:Number(order.posted_at),reference:'bank-exchange:'+order.id});
}
