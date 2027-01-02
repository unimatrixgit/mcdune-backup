export const ACTION_COOLDOWN_POLICY='action-cooldowns-v1';
const minute=60_000,hour=60*minute,day=24*hour;
export const REPEATABLE_COOLDOWNS=Object.freeze({PVP:15*minute,MOBS:5*minute,DEATH:30*minute,PVE:30*minute,SPICE:5*minute,CARGO:30*minute});
export const FAITH_DECISION_COOLDOWNS=Object.freeze({'holy-day':7*day,'sacred-bounty':7*day,'pilgrimage':day,'dispatch-prior':day,'prior-blessing':day});
export function decisionCooldownMs(decision){
 if(decision?.id==='politics.rebellion')return 15*day;
 if(Object.hasOwn(FAITH_DECISION_COOLDOWNS,decision?.id))return FAITH_DECISION_COOLDOWNS[decision.id];
 // Retain the accepted handover durations rather than silently shortening them.
 const match=typeof decision?.cost==='string'?decision.cost.match(/\/\s*(\d+)\s*(h|d)\b/):null;
 return match?Number(match[1])*(match[2]==='d'?day:hour):hour;
}
export function cooldownState(lastSuccessAt,durationMs,now){
 if(!Number.isSafeInteger(durationMs)||durationMs<=0||!Number.isSafeInteger(now)||now<0||lastSuccessAt!==null&&(!Number.isSafeInteger(lastSuccessAt)||lastSuccessAt<0))throw TypeError('Invalid cooldown record.');
 const cooldownUntil=lastSuccessAt===null?null:lastSuccessAt+durationMs;
 if(cooldownUntil!==null&&!Number.isSafeInteger(cooldownUntil))throw TypeError('Cooldown exceeds timestamp limits.');
 return {cooldownMs:durationMs,cooldownUntil,available:cooldownUntil===null||now>=cooldownUntil};
}
