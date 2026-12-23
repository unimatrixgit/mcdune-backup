import {QUEST_GUIDANCE} from '../control-panel/public/cp-v2/cp-v2-quest-guidance.mjs';
import {questRequirements} from '../control-panel/public/cp-v2/cp-v2-quest-channels.mjs';
import {MISSION_BRANCHES} from '../control-panel/public/cp-v2/cp-v2-progression-catalogue.mjs';
import {defaultQuestXP} from './progression-reward-defaults.mjs';
const spec={
 a:[['onboarding',1],['faction',1],['profile',1],['guild-travel',1],['citizen-introduction',1]],
 b:[['earned-minor',100000],['bank-deposit',1],['bank-transfer',1],['shop-purchase',1],['earned-minor',2500000],['earned-minor',10000000],['earned-minor',50000000]],
 c:[100,1000,5000,25000,100000,250000,500000,1000000].map(n=>['spice-harvest',n]),
 d:[['arrakduin-visit',1],['arrakduin-active-minutes',30],['sietch-discovery',1],['oasis-discovery',1],['accessible-planets',1],['arrakduin-active-minutes',600],['advanced-survival',1]],
 e:[1,5,20,50,100].map(n=>['jobs-completed',n]).concat([['employment',1],['wage-received',1]]),
 f:[['forum-registration',1],...[1,10,25,50,100].map(n=>['forum-contributions',n]),['recognition',1]],
 g:[['political-interface',1],['civic-activity',1],['civic-ballot-equivalent',1],['civic-additional',1],['public-event-equivalent',1]],
 h:[['faction-kit',1],['starter-kit-repair',1],['equipment-use',1],['mark-upgrade',1],['rarity-enhancement',1],['equipment-mark',7],['equipment-mark',12],['equipment-mark',14]],
 i:[['kit-design',1],['kit-publication',1],...[1,5,25,100,500].map(n=>['eligible-kit-sales',n])]
};
const objectives=Object.fromEntries(Object.entries(QUEST_GUIDANCE).map(([metric,guide])=>[metric,guide.objective]));
// Definitions are server-owned. Browser labels never supply counters, rewards or authority.
export const QUEST_DEFINITIONS=Object.freeze([...MISSION_BRANCHES.filter(b=>b.id!=='discoveries').flatMap(branch=>branch.missions.map((mission,index)=>{
 const [metric,target]=spec[branch.id][index]||[];if(!metric)throw Error('Missing quest condition '+mission.id);
 const previous=branch.missions[index-1],requires=previous?[previous.id]:[];
 return Object.freeze({...mission,...(objectives[metric]?{objective:objectives[metric]}:metric==='profile'?{objective:'Set a display name and write a biography of at least 10 characters.'}:{}),branch:branch.id,metric,target,executionRequirements:questRequirements(metric),requires,requiresAny:[],season:'S01',xp:defaultQuestXP({branch:branch.id},index),reward:null,revision:1});
})),...["MENTAT","READY"].map((step,index)=>Object.freeze({id:"S1-A-PROLOGUE-"+step,title:index?"Ready for your first passage":"Meet your House Mentat",objective:index?"Complete your original account setup, profile and starter kit after meeting your Mentat.":"Meet the adviser of your current House in the Guild lobby and acknowledge their introduction.",branch:"a",metric:index?"house-prologue-ready":"house-prologue-mentat",target:1,executionRequirements:Object.freeze({website:true,minecraft:true}),requires:index?["S1-A-PROLOGUE-MENTAT"]:[],requiresAny:[],season:"S01",xp:index?25:100,reward:null,revision:1,verifiedOnly:true,prologue:true})),...['company','clan'].flatMap(kind=>(kind==='company'?[1,3,5]:[1,5,10]).map((target,index)=>Object.freeze({
 id:`S1-ACQUIRE-${kind.toUpperCase()}-${target}`,title:`Acquire ${target} ${kind}${target===1?'':'s'}`,
 objective:QUEST_GUIDANCE['acquired-'+kind].objective,branch:'acquisitions',executionRequirements:questRequirements('acquisition'),optional:true,metric:`acquired-${kind}`,target,
 requires:index?[`S1-ACQUIRE-${kind.toUpperCase()}-${(kind==='company'?[1,3,5]:[1,5,10])[index-1]}`]:[],
 requiresAny:[],season:'S01',xp:defaultQuestXP({branch:'acquisitions',metric:`acquired-${kind}`},index),reward:null,revision:1
})))]);
export const QUEST_METRICS=Object.freeze([...new Set(QUEST_DEFINITIONS.map(d=>d.metric))]);
export const XP_POLICY=Object.freeze({version:1,base:25,seasonCap:100,season:'S01',months:6});
export function xpAtLevel(level,base=XP_POLICY.base){if(!Number.isSafeInteger(level)||level<1||level>1000||!Number.isSafeInteger(base)||base<1||base>100000)throw TypeError('Invalid XP curve');return base*level*(level-1)/2;}
export function levelForXP(xp,{base=XP_POLICY.base,cap=XP_POLICY.seasonCap}={}){if(cap===null)return unlimitedLevelForXP(xp,base);if(!Number.isSafeInteger(xp)||xp<0||!Number.isSafeInteger(cap)||cap<1||cap>1000)throw TypeError('Invalid XP state');let level=1;while(level<cap&&xp>=xpAtLevel(level+1,base))level++;return level;}
export function questPrerequisites(definition,claimed){return definition.requires.every(id=>claimed.has(id))&&(!definition.requiresAny.length||definition.requiresAny.some(id=>claimed.has(id)));}

// Only settled acquisitions count. Creating an entity is not acquiring one.
export function acquisitionMetric(kind,origin){
 if(kind==='clan'&&['conquest','bend-the-knee'].includes(origin))return 'acquired-clan';
 if(kind==='company'&&origin==='purchase')return 'acquired-company';
 return null;
}
export function questAwardXP(definition,baseXP){
 if(!Number.isSafeInteger(baseXP)||baseXP<0)throw TypeError('Invalid quest XP');
 const award=baseXP*(definition.optional?2:1);
 if(!Number.isSafeInteger(award))throw TypeError('Invalid quest XP');
 return award;
}
// This selects completion records only: it must never fabricate underlying
// gameplay facts or execute unperformed objectives' domain effects.
export function completionByXP(definitions,{earnedXP,thresholdXP,completed=new Set()}){
 if(!Number.isSafeInteger(earnedXP)||earnedXP<0||!Number.isSafeInteger(thresholdXP)||thresholdXP<1)throw TypeError('Invalid completion threshold');
 if(earnedXP<thresholdXP)return [];
 return definitions.filter(d=>!d.optional&&!completed.has(d.id)).map(d=>({definitionId:d.id,reason:'xp-threshold'}));
}

// POL has no game-design level cap; bounded integer storage still rejects overflow.
export function unlimitedLevelForXP(xp,base=XP_POLICY.base){
 if(!Number.isSafeInteger(xp)||xp<0||!Number.isSafeInteger(base)||base<1||base>100000)throw TypeError('Invalid XP state');
 const points=BigInt(xp),curve=BigInt(base);let lo=1,hi=Math.ceil(Math.sqrt(2*xp/base))+2;
 while(lo<hi){const mid=Math.ceil((lo+hi)/2),n=BigInt(mid);if(curve*n*(n-1n)/2n<=points)lo=mid;else hi=mid-1;}return lo;
}
