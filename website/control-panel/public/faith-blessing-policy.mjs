import {FAITH_DECISION_COOLDOWNS} from './action-cooldown-policy.mjs';
const hour=3600_000;
export const FAITH_BLESSINGS=Object.freeze([
 {id:'holy-day',catalogueId:'NF-08',title:'Holy Day',role:'doci',xp:2,dm:1,durationMs:hour,cooldownMs:FAITH_DECISION_COOLDOWNS['holy-day'],effect:'Double Personal and Reputation quest XP for the selected clan for one hour.'},
 {id:'sacred-bounty',catalogueId:'NF-09',title:'Sacred Bounty',role:'doci',xp:1,dm:2,durationMs:hour,cooldownMs:FAITH_DECISION_COOLDOWNS['sacred-bounty'],effect:'Double funded Reputation and R&D quest DM rewards for the selected clan for one hour.'},
 {id:'prior-blessing',catalogueId:'NF-10',title:'Blessed by the Prior',role:'prior',xp:2,dm:1,durationMs:15*60_000,cooldownMs:FAITH_DECISION_COOLDOWNS['prior-blessing'],effect:'Double Personal and Reputation quest XP for your assigned clan for fifteen minutes.'}
].flatMap(d=>[Object.freeze({...d,office:'muad_dib'}),Object.freeze({...d,id:({'holy-day':'sisterhood-discipline','sacred-bounty':'sisterhood-patronage','prior-blessing':'reverend-blessing'})[d.id],catalogueId:({'holy-day':'BG-01','sacred-bounty':'BG-03','prior-blessing':'BG-07'})[d.id],title:({'holy-day':'The Bene Gesserit Way','sacred-bounty':'Sisterhood Patronage','prior-blessing':"Sisterhood’s Favour"})[d.id],office:'veiled_concord'})]));
export const faithBlessing=id=>FAITH_BLESSINGS.find(d=>d.id===id||d.catalogueId===id)||null;
export const FAITH_BLESSING_CATALOGUE=Object.freeze(FAITH_BLESSINGS.map(d=>Object.freeze({id:d.catalogueId,title:d.title,effect:d.effect,office:d.office==='muad_dib'?'NF':'BG',level:0,xp:0,cost:'No charge / '+d.cooldownMs/86400_000+'d',cooldownMs:d.cooldownMs})));
