// Actual animal events, not inventory checks: each tier consumes a new range
// of cumulative, deduplicated entity receipts. The repeatable starts after 30.
export const FREMEN_FAUNA_TRACKS=Object.freeze([
 {key:'JK',species:'Jerboa',action:'kill',metric:'pol-jerboa-kill'},
 {key:'JB',species:'Jerboa',action:'breed',metric:'pol-jerboa-breed'},
 {key:'CK',species:'Chukka',action:'kill',metric:'pol-chukka-kill'},
 {key:'CB',species:'Chukka',action:'breed',metric:'pol-chukka-breed'}
].map(t=>Object.freeze({...t,issuer:t.action==='kill'?'chani':'shadout_mapes',issuerName:t.action==='kill'?'Chani':'Shadout Mapes',finalId:'POL-FREMEN-'+t.key+'-03'})));
const tiers=[5,10,15];
// Existing POL mission reward scale: small/medium personal XP and DM, with
// the current mentor payer and faith policy applied by the central engine.
export const FREMEN_REWARD_TIERS=Object.freeze([{xp:150,personalXP:20,amountMinor:12500},{xp:250,personalXP:30,amountMinor:20000},{xp:400,personalXP:50,amountMinor:35000}].map(Object.freeze));
export const FREMEN_REPEAT_REWARD=FREMEN_REWARD_TIERS[1];
export const FREMEN_TURNIN_TRACKS=Object.freeze([25,50].map(units=>Object.freeze({key:'JM'+units,metric:'pol-jerboa-meat-'+units,kind:'husbandry_meat_'+units,units,title:'Supply cooked Jerboa meat · '+units,objectiveUnit:'cooked Jerboa meat surrendered to Shadout Mapes',...FREMEN_REWARD_TIERS[units===25?1:2],issuer:'shadout_mapes',issuerName:'Shadout Mapes'})));
export const fremenInitialReward=d=>d.faction==='fremen'&&Number.isSafeInteger(d.amountMinor)?{schema:'pol-dm-reward-v1',amountMinor:d.amountMinor}:null;
export const FREMEN_HUSBANDRY_TASKS=Object.freeze([
 ['normal_litter','A New Litter','Feed two adult Jerboa refined spice and complete an ordinary litter of four new offspring.',1],
 ['instant_litter','The Spice Breeder','Feed an adult Jerboa a genuine spice block and successfully produce the instant litter of four.',1],
 ['collect_egg','Gather Chukka Eggs','Collect a freshly laid native Chukka egg on Arrakis.',1],
 ['collect_hide','Gather Jerboa Hide','Collect a genuine new Jerboa hide dropped by a native animal.',1],
 ['hide_paste','Make Jerboa Hide Paste','Craft Jerboa hide with a genuine Water Vial to make Jerboa Hide Paste.',1],
 ['leather','Cure the Hide','Smoke Jerboa Hide Paste and collect four genuine Jerboa Leather from a smoker.',4],
 ['spice_paste','Make Spice Paste','Craft genuine spice and an acacia sapling into Spice Paste.',1],
 ['spice_bread','Bake Spice Bread','Prepare Bio Paste and collect genuine Spice Bread from a smoker.',1],
 ['spice_cake','Bake Spice Cake','Craft Spice Dough, three Chukka eggs and a Water Vial into Spice Cake.',1],
 ['spice_blow','Find the Spice Blow','Discover and trigger a generated spice blow on Arrakis.',1],
 ['large_worm','Ride the Shai-Hulud','Successfully tame an actual large sandworm using the native game mechanic.',1],
 ['tiny_worm','A Tiny Companion','Tame a wild tiny worm pet with Jerboa stew.',1]
].map(([key,title,objective,target],i)=>Object.freeze({key,kind:'husbandry_'+key,metric:'pol-husbandry-'+key.replaceAll('_','-'),id:'POL-FREMEN-TRAIN-'+String(i+1).padStart(2,'0'),title,objective,target})));
const tasks=FREMEN_HUSBANDRY_TASKS.map((t,i)=>Object.freeze({...t,issuer:['large_worm','tiny_worm'].includes(t.key)?'chani':t.key==='spice_blow'?'liet_kynes':'shadout_mapes',issuerName:['large_worm','tiny_worm'].includes(t.key)?'Chani':t.key==='spice_blow'?'Liet-Kynes':'Shadout Mapes',faction:'fremen',branch:'fremen-husbandry',displayUnits:t.target,requires:i?[FREMEN_HUSBANDRY_TASKS[i-1].id]:[],requiresAny:[],season:'S01',revision:1,optional:false,verifiedOnly:true,xpType:'pol',...FREMEN_REWARD_TIERS[i>=9?2:i>=4?1:0]}));
export const FREMEN_HUSBANDRY_BRANCH=Object.freeze({id:'fremen-husbandry',office:null,faction:'fremen',title:'Fremen Training · Husbandry & Agriculture',issuer:'shadout_mapes',issuerName:'Shadout Mapes',theme:'Verified desert animal husbandry and hunting',xpType:'pol',decisions:[],quests:Object.freeze([...FREMEN_FAUNA_TRACKS.flatMap(track=>tiers.map((units,i)=>Object.freeze({
 id:'POL-FREMEN-'+track.key+'-0'+(i+1),title:(track.action==='kill'?'Hunt ':'Breed ')+track.species+' · '+units,
 objective:(track.action==='kill'?'Defeat ':'Breed ')+units+' new '+track.species+' on Arrakis. Only verified '+(track.action==='kill'?'kill events':'new offspring')+' count; previously credited animals never count again.',
 issuer:track.issuer,issuerName:track.issuerName,faction:'fremen',branch:'fremen-husbandry',metric:track.metric,target:tiers.slice(0,i+1).reduce((a,b)=>a+b,0),displayUnits:units,
 requires:i?['POL-FREMEN-'+track.key+'-0'+i]:[],requiresAny:[],season:'S01',revision:1,optional:false,verifiedOnly:true,xpType:'pol',...FREMEN_REWARD_TIERS[i]
}))),...tasks])});
export const isFaunaMetric=metric=>FREMEN_FAUNA_TRACKS.some(t=>t.metric===metric)||FREMEN_HUSBANDRY_TASKS.some(t=>t.metric===metric)||FREMEN_TURNIN_TRACKS.some(t=>t.metric===metric);
