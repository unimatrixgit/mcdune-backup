import {verifiedPOLActivities} from './pol-activity-events.mjs';
export const SMUGGLER_PERMISSION_MS=3600000;
export async function activeSmugglerPermit(db,keys,user,uuid,now=Date.now()){
 if(!keys||!db.polActivityEventsEnabled)return null;
 const seasons=await db.query("SELECT season_id,starts_at,ends_at FROM jarvis_pol_progression_seasons WHERE state='active' AND starts_at<=? AND ends_at>?",[now,now]);
 if(seasons.length!==1)return null;const season=seasons[0];
 const proof=await verifiedPOLActivities(db,keys,{accountId:user.id,minecraftUuid:uuid.toLowerCase(),seasonId:season.season_id,startsAt:Number(season.starts_at),endsAt:Number(season.ends_at),now,metric:"pol-smuggler-introduction"});
 let active=null;
 for(const row of proof.smugglerIntroductions||[]){if(row.occurredAt>now)continue;if(!active||row.occurredAt>=active.expiresAt)active={keyId:row.keyId,expiresAt:Math.min(row.occurredAt+SMUGGLER_PERMISSION_MS,Number(season.ends_at))};}
 return active&&active.expiresAt>now?active:null;
}
