import {createImperialRaidQuests,isImperialRaidQuest} from './imperial-raid-quests.mjs';
import {awardOrganisationMission} from './organisation-quest-rewards.mjs';
import {faithQuestEvidence} from './faith-quest-evidence.mjs';
import {mentorAward,currentMentorPolicy,mentorXP} from './pol-mentor-rewards.mjs';
import {grantSmugglerAffiliations,readSmugglerAffiliations} from './clandestine-institutions.mjs';
import {createPOLProgression} from './progression-pol.mjs';
import {createSystemCharacters} from './system-characters.mjs';
import {POL_QUEST_BRANCHES,POL_QUEST_DEFINITIONS} from '../control-panel/public/cp-v2/cp-v2-pol-quest-catalogue.mjs';
import {verifiedPOLActivities} from './pol-activity-events.mjs';
import {verifiedPOLDeathTotals} from './pol-death-evidence.mjs';
import {repeatableDefinitions} from './pol-repeatable-quests.mjs';
import {createHash} from 'node:crypto';
import {applyElytraAlternative,flightDossier} from './elytra-quest-policy.mjs';
import {currentResearchDefinitions,researchEvidence,authorizeResearchClaim} from './organisation-research.mjs';
import {RESEARCH_COOLDOWN_MS} from '../control-panel/public/organisation-research-policy.mjs';
import {awardResearch} from './organisation-research-rewards.mjs';
import {faithMultipliers,faithAward} from './faith-blessings.mjs';
import {warQuestEvidence} from './war-quest-evidence.mjs';
import {currentFremen} from './fremen-quest-authority.mjs';
import {creditXP} from './progression-xp-ledger.mjs';
import {lockXPAccount,readActiveXPSeason,saveXPAccount} from './progression-xp-store.mjs';
import {xpAtLevel} from './progression-definitions.mjs';
import {deriveSmugglerDeliveryObjectives} from './smuggler-delivery-evidence.mjs';
import {polSupplyTask} from '../control-panel/public/cp-v2/cp-v2-pol-supply-policy.mjs';
import {polQuestDialogue,polQuestContact} from '../control-panel/public/cp-v2/cp-v2-pol-dialogue.mjs';
import {collectPOLAcquisition} from './pol-acquisition-evidence.mjs';
import {derivePOLContractMissions} from './pol-contract-mission-evidence.mjs';
export function createPOLProgressionRuntime(central,keys,{clock=Date.now,verifyObservation=null,bank=null}={}){
 const observer=Object.freeze({internal:'pol-key-source-reader'});
 const raidQuests=central.imperialRaidsEnabled?createImperialRaidQuests(central,keys,{clock}):null;
 const resolvePlayer=async id=>(await central.query("SELECT id,username,display_name,role FROM site_accounts WHERE id=? AND password_hash NOT LIKE '!%'",[id]))[0]||null;
 const authorizePlayer=async(actor,store)=>{
  if(typeof actor.revalidate==='function'&&(await actor.revalidate())?.id!==actor.id)return false;
  return !!(await store.query("SELECT id FROM site_accounts WHERE id=? AND password_hash NOT LIKE '!%'",[actor.id]))[0];
 };
 const authorizeIssuer=async(tx,definition)=>{
  const bound=await tx.first('SELECT key_id FROM jarvis_system_identities WHERE character_key=?',[definition.issuer]);if(!bound)throw Error('POL quest issuer is unavailable');
  await tx.first('SELECT id FROM organisation_keys WHERE id=? FOR UPDATE',[bound.key_id]);
  const identity=await createSystemCharacters(tx,keys,{authorizeOperator:async()=>false}).inspect(definition.issuer);
  if(!identity?.capabilities.includes('quest.issue'))throw Error('POL quest issuer is unavailable');return identity;
 };
 async function evidence(actor,store=central,{lock=false}={}){
  if(!central.polActivityEventsEnabled)return null;
  const now=clock(),seasons=await store.query("SELECT season_id,starts_at,ends_at FROM jarvis_pol_progression_seasons WHERE state='active' AND starts_at<=? AND ends_at>?"+(lock?' FOR UPDATE':''),[now,now]);if(seasons.length!==1)throw Error('Current POL season required');
  const links=await store.query('SELECT minecraft_uuid FROM site_game_links WHERE user_id=?'+(lock?' FOR UPDATE':''),[actor.id]);if(links.length!==1)throw Error('Current activity identity required');
  const season=seasons[0],input={accountId:actor.id,minecraftUuid:links[0].minecraft_uuid.toLowerCase(),seasonId:season.season_id,startsAt:Number(season.starts_at),endsAt:Number(season.ends_at),now,lock},activity=await verifiedPOLActivities(store,keys,input);
  if(central.smugglerContractsEnabled){for(const metric of ['pol-sealed-cargo','pol-restricted-delivery','pol-alternate-route','pol-opposed-delivery','pol-ghost-cargo'])activity.totals.delete(metric);for(const [metric,value]of deriveSmugglerDeliveryObjectives(activity.smugglerDeliveries||[]))activity.totals.set(metric,value);}
  if(central.polContractMissionsEnabled)await derivePOLContractMissions(store,actor,input,activity);
  if(central.polRepeatablesEnabled){const deaths=await verifiedPOLDeathTotals(store,keys,input);for(const [metric,value]of deaths.totals)activity.totals.set(metric,value);activity.proofIds.push(...deaths.proofIds);}
  if(central.organisationResearchEnabled){const research=await researchEvidence(store,actor.id,season.season_id);for(const [metric,value]of research.totals)activity.totals.set(metric,value);activity.proofIds.push(...research.proofIds);}
  if(bank){const war=await warQuestEvidence(bank,store,input);for(const [metric,value]of war.totals)activity.totals.set(metric,value);activity.proofIds.push(...war.proofIds);}
  if(central.clanFaithEnabled){const faith=await faithQuestEvidence(store,input);for(const [metric,value]of faith.totals)activity.totals.set(metric,value);activity.proofIds.push(...faith.proofIds);}
  if(central.spiceUpgradeEnabled)for(const [raw,metric]of [['flight-spice','pol-spice-upgrade-raw'],['flight-refined','pol-spice-upgrade-refined'],['flight-contaminated','pol-spice-upgrade-contaminated']])activity.totals.set(metric,activity.totals.get(raw)||0);applyElytraAlternative(activity.totals);return {...activity,season};
 }
 const adapters={clock,authorizePlayer,authorizeIssuer,resolvePlayer,
  resolveAward:async(actor,definition,tx,award)=>{const boost=await faithMultipliers(central,tx.sourceStore||tx,actor.id,{clock}),issuer=await authorizeIssuer(tx,definition),result=await mentorAward(tx,keys,{actor,definition,issuer,award,enabled:central.polMentorBonusEnabled});
   if(definition.faction==='fremen'&&definition.personalXP){const raw=tx.sourceStore;if(!raw)throw Error('Atomic personal reward store required');const now=clock(),season=await readActiveXPSeason(raw,now,definition.season),state=await lockXPAccount(raw,actor.id,now),capXP=Number(season.level_cap)===0?Number.MAX_SAFE_INTEGER:xpAtLevel(Number(season.level_cap),Number(season.curve_base)),xp=definition.personalXP*boost.xp;await saveXPAccount(raw,actor.id,creditXP(state,xp,{capXP}),season,award.keyId,'fremen-husbandry-claimed',{definitionId:definition.id,xp},now);}
   return faithAward(definition.research?await awardResearch(tx,actor,definition,result,{clock,personalMultiplier:boost.xp}):definition.faithMission?await awardOrganisationMission(tx,actor,definition,issuer,result,{clock,personalMultiplier:boost.xp,mentorEnabled:central.polMentorBonusEnabled}):result,boost);},
  authorizeObservation:async(actor,input,store)=>actor===observer||typeof verifyObservation==='function'&&await verifyObservation(actor,input,store),verifyAcquisition:async()=>false,
  authorizeClaim:async(actor,definition,polStore)=>{
   if(definition.faction==='fremen'&&!await currentFremen(polStore,actor.id,{lock:true}))return false;
   if(definition.research)return authorizeResearchClaim(central,polStore,actor,definition,{clock});
   // An explicitly supplied authoritative adapter retains its existing contract.
   if(typeof verifyObservation==='function')return true;
   // polStore already rewrites the fixed table namespace. The evidence tables
   // and original account/key stores are deliberately outside that rewrite.
   const proof=await evidence(actor,polStore,{lock:true});if(!proof||(proof.totals.get(definition.metric)||0)<definition.target)return false;
   if(central.secondaryAffiliationsEnabled&&definition.id==='POL-SMUGGLERS-01')await grantSmugglerAffiliations(polStore,keys,actor,{clock});return true;
  }
 };
 const arcAvailable=d=>d.branch!=='leto-search'||central.letoQuestEnabled===true;
 const unrestrictedDefinitions=POL_QUEST_DEFINITIONS.filter(d=>arcAvailable(d)&&!d.faction&&(d.branch!=='bounty-jobs'||central.bountyQuestsEnabled)&&(d.branch!=='spice-upgrading'||central.spiceUpgradeEnabled)),engine=createPOLProgression(central,keys,{...adapters,definitions:unrestrictedDefinitions});
 async function engineFor(actor,requestedDefinitionId=null){
  const faction=central.faunaQuestsEnabled&&await currentFremen(central,actor.id)?'fremen':null;
  if(!central.polRepeatablesEnabled&&!central.organisationResearchEnabled&&!faction)return {engine,definitions:unrestrictedDefinitions};
  const definitions=[...POL_QUEST_DEFINITIONS.filter(d=>arcAvailable(d)&&(!d.faction||d.faction===faction)&&(d.branch!=='bounty-jobs'||central.bountyQuestsEnabled)&&(d.branch!=='spice-upgrading'||central.spiceUpgradeEnabled)),...(central.polRepeatablesEnabled?await repeatableDefinitions(central,actor,{requestedDefinitionId,faction}):[]),...await currentResearchDefinitions(central,actor,{clock,requestedDefinitionId})];
  const scoped={...adapters,authorizeIssuer:async(tx,d)=>{if(d.faction==='fremen'&&!await currentFremen(tx,actor.id,{lock:true}))throw Error('Current Fremen character required');return authorizeIssuer(tx,d);},definitions};
  return {engine:createPOLProgression(central,keys,scoped),definitions};
 }
 const quests=Object.freeze({...engine,
  async start(actor,input){if(raidQuests&&isImperialRaidQuest(input.definitionId))return raidQuests.start(actor,input);return (await engineFor(actor,input.definitionId)).engine.start(actor,input);},
  async claim(actor,input){if(raidQuests&&isImperialRaidQuest(input.definitionId))return raidQuests.claim(actor,input);return (await engineFor(actor,input.definitionId)).engine.claim(actor,input);},
  async observe(actor,input){return (await engineFor({id:input.accountId})).engine.observe(actor,input);},
  async list(actor){const current=await engineFor(actor),result=await current.engine.list(actor),proof=typeof verifyObservation==='function'||result.state!=='active'?null:await evidence(actor);
   const claimedIds=result.quests.filter(q=>q.state==='claimed'&&q.keyId).map(q=>q.keyId),claimedAwards=new Map((claimedIds.length?await central.query('SELECT key_id,xp FROM jarvis_pol_quest_claims WHERE account_id=? AND key_id IN ('+claimedIds.map(()=>'?').join(',')+')',[actor.id,...claimedIds]):[]).map(r=>[r.key_id,Number(r.xp)]));
   const researchLast=central.organisationResearchEnabled?(await central.query("SELECT MAX(c.claimed_at) claimed_at FROM jarvis_pol_quest_claims c JOIN jarvis_pol_quest_states s ON s.key_id=c.key_id WHERE c.account_id=? AND s.definition_id LIKE 'RD-%'",[actor.id]))[0]?.claimed_at:null;
   const faith=await faithMultipliers(central,central,actor.id,{clock}),fremenIds=current.definitions.filter(d=>d.faction==='fremen').map(d=>d.id),fremenRewards=new Map((fremenIds.length?await central.query('SELECT definition_id,reward_json FROM jarvis_pol_quest_config WHERE definition_id IN ('+fremenIds.map(()=>'?').join(',')+')',fremenIds):[]).map(r=>[r.definition_id,r.reward_json?JSON.parse(r.reward_json):null]));
   const bonusPolicy=central.polMentorBonusEnabled?await currentMentorPolicy(central):null,bonusIssuers=new Map();
   if(bonusPolicy){const characters=createSystemCharacters(central,keys,{authorizeOperator:async()=>false});for(const issuer of new Set(current.definitions.map(d=>d.issuer))){const identity=await characters.inspect(issuer);bonusIssuers.set(issuer,!!identity?.capabilities.includes('quest.reward-bonus'));}}
   const view={...result,affiliations:central.secondaryAffiliationsEnabled?await readSmugglerAffiliations(central,keys,actor.id):[],quests:result.quests.map(q=>{const d=current.definitions.find(d=>d.id===q.id),verified=typeof verifyObservation==='function'||!!proof&&(proof.totals.get(q.metric)||0)>=q.target,derived=!!(d.repeatable||d.research)&&q.revision===null,baseXP=derived?d.xp:q.xp,xp=claimedAwards.has(q.keyId)?claimedAwards.get(q.keyId):Number.isSafeInteger(baseXP)&&bonusPolicy&&bonusIssuers.get(d.issuer)?mentorXP(baseXP,bonusPolicy.xpBonusBps):baseXP;return {...q,npcRole:d.npcRole||polQuestContact(d),dialogue:d.dialogue||polQuestDialogue(d),...(central.polSupplyEnabled&&polSupplyTask(q.id)?{supply:polSupplyTask(q.id)}:{}),...(d.faction==='fremen'?{personalXP:d.personalXP,baseDMMinor:(fremenRewards.has(d.id)?fremenRewards.get(d.id):d.reward)?.amountMinor??null}:{}),...(q.metric==='pol-repeat-spice'&&q.state!=='claimed'&&proof?{progress:Math.min(q.target,proof.totals.get(q.metric)||0)}:{}),...(d.research?{research:{owner:d.owner,kind:d.kind,tier:d.tier,samples:d.samples,reputationLevel:d.reputationLevel,personalXP:d.personalXP,organisationDM:d.amountMinor/100}}:{}),baseXP,xp,mentorBonusXP:q.state==='claimed'?null:Number.isSafeInteger(xp)?xp-baseXP:0,revision:derived?1:q.revision,rewardConfigured:derived||q.rewardConfigured,canClaim:(q.canClaim||derived&&q.state==='completed')&&verified&&(!q.cooldownUntil||q.cooldownUntil<=clock()),...(q.state==='completed'&&!verified?{state:q.keyId?'active':'not-started'}:{})};}).map(q=>q.state==='claimed'||faith.xp===1||!Number.isSafeInteger(q.xp)?q:{...q,faithBonusXP:q.xp,xp:q.xp*2}).map(flightDossier).map(q=>{if(!q.research||q.state==='claimed')return q;const until=researchLast==null?null:Number(researchLast)+RESEARCH_COOLDOWN_MS,available=(!until||until<=clock())&&result.profile.level>=q.research.reputationLevel;return {...q,canClaim:q.canClaim&&available,canStart:q.canStart&&available,cooldownUntil:until&&until>clock()?until:null,cooldownMs:RESEARCH_COOLDOWN_MS};}).map(q=>{const d=current.definitions.find(d=>d.id===q.id);if(!d?.displayUnits)return q;const offset=d.target-d.displayUnits;return {...q,target:d.displayUnits,progress:Math.max(0,Math.min(d.displayUnits,q.progress-offset))};}),xpType:'pol',branches:[...(central.organisationResearchEnabled?[{id:'rd',title:'Organisation R&D',theme:'Specialist rarity and MK research'}]:[]),...POL_QUEST_BRANCHES.filter(b=>current.definitions.some(d=>d.branch===b.id)).map(b=>({id:b.id,title:b.title,theme:b.theme})),...(central.polRepeatablesEnabled?[{id:'spice-harvesting',title:'Official Spice Harvesting',theme:'Verified native harvesting, not sales'},{id:'repeatables',title:'Ongoing duties',theme:'Verified repeating objectives'}]:[])]};
   return raidQuests?{...view,quests:[...view.quests,...(await raidQuests.list(actor)).quests]}:view;
  }
 });
 async function collect(actor){
  if(!await authorizePlayer(actor,central))throw Error('Current player identity required');if(raidQuests)await raidQuests.collect(actor);let acquisitionAvailable=true;if(bank)try{await collectPOLAcquisition(central,bank,keys,actor,{clock});}catch{acquisitionAvailable=false;}const proof=await evidence(actor);if(!proof)return {state:'verified-key-sources',sources:[{source:'pol-activity-keys',available:false,reason:'pending-verified-producer'}]};
  const digest=createHash('sha256').update(JSON.stringify(proof.proofIds)).digest('hex');
  const current=await engineFor(actor),metrics=new Set(current.definitions.map(d=>d.metric));for(const [metric,value]of proof.totals)if(metrics.has(metric))await current.engine.observe(observer,{accountId:actor.id,seasonId:proof.season.season_id,metric,value,eventId:'pol-activity:'+actor.id+':'+metric+':'+digest.slice(0,32),source:'verified-activity-key'});
  if((proof.totals.get('flight-elytra-acquired')||0)>0)await current.engine.completeVerifiedBranch(actor,'elytra',{exclude:['POL-ELYTRA-MERGE']});
  return {state:'verified-key-sources',sources:[{source:'pol-activity-keys',available:true,verifiedEvents:proof.proofIds.length},...(bank?[{source:'posted-exchange-mission',available:acquisitionAvailable}]:[])]};
 }
 return Object.freeze({quests,collect});
}
