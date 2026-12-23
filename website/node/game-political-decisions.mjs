import {gameAuthorized,validUuid,json} from './game-link.mjs';
import {POLITICAL_DECISIONS,politicalDecision} from '../control-panel/public/political-decision-policy.mjs';
import {PASSAGE_HOUSES} from '../control-panel/public/imperial-passage-policy.mjs';
import {TRADE_DECISIONS,TRADE_WORLDS,tradeDecision} from '../control-panel/public/world-trade-policy.mjs';
import {HOUSE_FAITH_DECISIONS} from '../control-panel/public/house-faith-policy.mjs';
import {CLAN_FAITH_DECISIONS,clanFaithDecision} from '../control-panel/public/clan-faith-policy.mjs';
import {NAIB_COUNCIL_DECISIONS} from '../control-panel/public/naib-council-policy.mjs';
import {FAITH_BLESSINGS} from '../control-panel/public/faith-blessing-policy.mjs';

const roleOffice=Object.freeze({thufir_hawat:'atreides',piter_de_vries:'harkonnen',hasimir_fenring:'corrino',roma_atani:'ordos',imperial_attendant:'emperor',stilgar:'fremen',jessica_atreides:'veiled_concord',gaius_helen_mohiam:'veiled_concord',alia_atreides:'muad_dib',edric:'spacing_guild',guild_navigator:'spacing_guild',duncan_idaho:'clan_delegate'});
const clanParameters=clans=>clans.filter(c=>validUuid(c.id)).map(c=>({value:c.id,label:c.name}));
const nativeKind=d=>d.kind==='report'&&d.reportType!=='political'?'report':d.kind==='tariff'?'tariff':d.kind==='guild-discount'?'guild-discount':null;
// The native bridge is only a transport for the existing paid decision service.
// Existing authority, mandate, account, fee, cooldown and replay checks remain there.
export function createGamePoliticalDecisionsAPI(db,settings,service,{imperialPassage=null,worldTrade=null,houseFaith=null,clanFaith=null,faithBlessings=null,naibCouncil=null,naibPetitions=null}={}){
 return async request=>{
  if(!gameAuthorized(request,settings))return json({message:'Unauthorized'},401);
  if(request.method!=='POST'||new URL(request.url).search||!/^application\/json(?:;|$)/i.test(request.headers.get('content-type')||''))return json({message:'A current native decision request is required.'},400);
  let input;try{const raw=await request.text();if(raw.length>4096)throw Error();input=JSON.parse(raw);}catch{return json({message:'Invalid decision request.'},400);}
  const office=Object.hasOwn(roleOffice,input?.npcRole)?roleOffice[input.npcRole]:null;if((!office&&(input?.action!=='read'||Object.hasOwn(input,'npcRole')))||!validUuid(input?.uuid)||!['read','execute'].includes(input?.action))return json({message:'Choose a registered political contact.'},400);
  try{
   const users=await db.query("SELECT a.id,a.username,a.display_name,a.role FROM site_accounts a JOIN site_game_links l ON l.user_id=a.id WHERE LOWER(l.minecraft_uuid)=? AND a.password_hash NOT LIKE '!%' AND a.role NOT IN ('system_account','official_account','memorial')",[input.uuid.toLowerCase()]);if(users.length!==1)return json({message:'Link your active player account.'},403);const actor=users[0];
   if(input.action==='read'){
    const fields=office?'action,npcRole,uuid':'action,uuid';
    if(Object.keys(input).sort().join(',')!==fields)return json({message:'Identity overrides are not accepted.'},400);
    const scoped=Boolean(office);
    const contacts=scoped?[[input.npcRole,office]]:[...new Map(Object.entries(roleOffice).reverse().map(([role,scope])=>[scope,[role,scope]])).values()];
    const decisions=[];
    for(const [npcRole,office] of contacts){
     const reads=await Promise.allSettled(POLITICAL_DECISIONS.filter(d=>d.office===office).map(async d=>{const r=await service.read(actor,d.id);if(!r.canExecute)return null;const kind=nativeKind(d);return {id:d.id,title:d.title,level:d.level,feeMinor:String(d.feeMinor),reputation:d.xp,dialogue:d.dialogue,kind:kind||'website',accounts:r.accounts||[],...(kind==='tariff'?{parameters:[0,1,2,3,4,5].map(v=>({value:String(v),label:v+'%'}))}:kind==='guild-discount'?{parameters:PASSAGE_HOUSES.map(h=>({value:h.id,label:h.name}))}:{})};}));
     const additional=[];
     if(imperialPassage&&office==='emperor')additional.push(async()=>{const r=await imperialPassage.read(actor);return r.canExecute?{id:'IMP-10',title:'Imperial Arrakis passage',kind:'imperial-passage',fundingRequired:false,level:0,feeMinor:'0',reputation:0,parameters:[{value:'none',label:'Revoke additional passage'},...PASSAGE_HOUSES.map(h=>({value:h.id,label:h.name}))],dialogue:{introduction:'Select one native-world House or repeal the previous grant. The next decision is available seven days later.'},accounts:[]}:null;});
     if(worldTrade)for(const d of TRADE_DECISIONS.filter(d=>d.office===office))additional.push(async()=>{const r=await worldTrade.read(actor,d.id);return r.canExecute?{id:d.id,title:d.title,level:d.level,kind:d.kind==='tax'?'trade-tax':'trade-embargo',fundingRequired:false,feeMinor:'0',reputation:0,parameters:d.kind==='tax'?(r.bankReady?[0,1,2,3,4,5]:[0]).map(v=>({value:String(v),label:v+'%'})):TRADE_WORLDS.map(w=>({value:w.id,label:w.name})),dialogue:{introduction:d.effect},accounts:[]}:null;});
     if(houseFaith)for(const d of HOUSE_FAITH_DECISIONS.filter(d=>d.office===office))additional.push(async()=>{const r=await houseFaith.read(actor,d.id);return r.canPropose?{id:d.id,title:d.title,level:d.level,kind:'website',dialogue:{introduction:d.effect},accounts:[]}:null;});
     if(clanFaith)for(const d of CLAN_FAITH_DECISIONS.filter(d=>d.office===office))additional.push(async()=>{const clans=await clanFaith.eligibleClans(actor,office),parameters=clanParameters(clans);return parameters.length?{id:d.id,title:d.title,level:d.level,kind:parameters.length<=17?'faith-conversion':'website',fundingRequired:false,feeMinor:'0',reputation:0,parameters,dialogue:{introduction:d.effect},accounts:[]}:null;});
     if(faithBlessings&&['veiled_concord','muad_dib'].includes(office))additional.push(async()=>{const r=await faithBlessings.read(actor),eligible=new Map();for(const clan of r.clans||[])for(const d of clan.decisions||[])if(d.available&&d.office===office&&validUuid(clan.id)){if(!eligible.has(d.catalogueId))eligible.set(d.catalogueId,{id:d.catalogueId,title:d.title,kind:'faith-blessing',fundingRequired:false,feeMinor:'0',reputation:0,parameters:[],dialogue:{introduction:d.effect},accounts:[]});eligible.get(d.catalogueId).parameters.push({value:clan.id,label:clan.name});}return [...eligible.values()].map(d=>({...d,parameters:[...new Map(d.parameters.map(p=>[p.value,p])).values()],kind:d.parameters.length<=17?'faith-blessing':'website'}));});
     if(naibCouncil&&office==='fremen')additional.push(async()=>{const r=await naibCouncil.context(actor);return [...(r.proposalKinds||[]),...(r.rejections?.length?[{canPropose:true,decisionId:'FRE-05'}]:[])].filter(p=>p.canPropose&&p.decisionId).map(p=>{const d=NAIB_COUNCIL_DECISIONS.find(d=>d.id===p.decisionId);return d?{id:d.id,title:d.title,level:d.level,feeMinor:String(d.feeMinor),reputation:d.xp,kind:'website',dialogue:{introduction:d.effect||'Review the current Council proposal, funding and independent sietch vote.'},accounts:[]}:null;}).filter(Boolean);});
     if(naibPetitions&&office==='fremen')additional.push(async()=>{const r=await naibPetitions.context(actor);return r.canExecute?{id:r.id,title:r.title,level:r.level,feeMinor:String(r.feeMinor),reputation:r.xp,kind:'website',dialogue:{introduction:r.effect},accounts:[]}:null;});
     const extra=await Promise.allSettled(additional.map(f=>f()));
      decisions.push(...[...reads,...extra].filter(r=>r.status==='fulfilled'&&r.value).flatMap(r=>r.value).map(d=>scoped?d:({...d,npcRole})));
    }
    return json({ok:true,decisions});
   }
   const conversion=clanFaithDecision(input.decisionId),blessing=FAITH_BLESSINGS.find(d=>d.catalogueId===input.decisionId);
   if(conversion||blessing){
    const d=conversion||blessing,fields=['action','npcRole','uuid','decisionId','requestId','confirmed','parameter'];
    if(d.office!==office||Object.keys(input).length!==fields.length||fields.some(k=>!Object.hasOwn(input,k))||input.confirmed!==true||!validUuid(input.requestId)||!validUuid(input.parameter)||(conversion?!clanFaith:!faithBlessings))return json({message:'Review the eligible faith decision through its current workflow.'},400);
    const payload={decisionId:d.id,requestId:input.requestId,clanId:input.parameter};
    return json(conversion?await clanFaith.offer(actor,{...payload,confirmed:true}):await faithBlessings.grant(actor,payload));
   }
   const trade=tradeDecision(input.decisionId),passage=input.decisionId==='IMP-10';
   if(passage||trade){
    const fields=['action','npcRole','uuid','decisionId','requestId','confirmed','parameter'];
    if(Object.keys(input).length!==fields.length||fields.some(k=>!Object.hasOwn(input,k))||input.confirmed!==true||!validUuid(input.requestId)||typeof input.parameter!=='string'||(passage?office!=='emperor'||!imperialPassage:trade.office!==office||!worldTrade))return json({message:'Review the eligible decision through its current workflow.'},400);
    if(passage){if(input.parameter!=='none'&&!PASSAGE_HOUSES.some(h=>h.id===input.parameter))return json({message:'Choose one registered native House or revoke the grant.'},400);return json(await imperialPassage.grant(actor,{houses:input.parameter==='none'?[]:[input.parameter],requestId:input.requestId}));}
    if(trade.kind==='tax'&&!/^[0-5]$/.test(input.parameter)||trade.kind==='embargo'&&!TRADE_WORLDS.some(w=>w.id===input.parameter))return json({message:'Select a registered trade parameter.'},400);
    return json(await worldTrade.execute(actor,{decisionId:trade.id,requestId:input.requestId,confirmed:true,...(trade.kind==='tax'?{percent:Number(input.parameter)}:{world:input.parameter})}));
   }
   const d=politicalDecision(input.decisionId),kind=d&&nativeKind(d),fields=['action','npcRole','uuid','decisionId','requestId','sourceAccount','confirmed',...(kind==='tariff'||kind==='guild-discount'?['parameter']:[])];
   if(!d||d.office!==office||!kind||Object.keys(input).length!==fields.length||fields.some(k=>!Object.hasOwn(input,k))||input.confirmed!==true||!validUuid(input.requestId)||typeof input.sourceAccount!=='string'||! /^\d{1,12}$/.test(input.sourceAccount))return json({message:'Review the eligible decision through its current workflow.'},400);
   const payload={decisionId:d.id,requestId:input.requestId,sourceAccount:input.sourceAccount,confirmed:true};if(kind==='tariff'){if(! /^[0-5]$/.test(input.parameter))return json({message:'Choose a current surcharge.'},400);payload.percent=Number(input.parameter);}if(kind==='guild-discount')payload.house=input.parameter;
   return json(await service.execute(actor,payload));
  }catch(error){return json({message:error.status?error.message:'The decision was not confirmed. Review the current website record.'},error.status||503);}
 };
}
