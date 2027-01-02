import {createHash} from 'node:crypto';
import {atomicBankAccess} from './atomic-bank-access.mjs';
import {boardReadStore} from './board-deed-source.mjs';
import {readGameNativeState} from './game-native-state.mjs';
import {buildClanCampaignSnapshot} from './war-rosters.mjs';
import {lockWarCalendar} from './war-muster.mjs';
import {launchVerifiedWarCampaign} from './war-campaign-store.mjs';
import {eventInput} from './jarvis-events.mjs';
import {createRealmEventRecord} from './realm-event-records.mjs';
import {paxBlocksWar} from './imperial-pax.mjs';
import {lockImperialRaidGuard} from './imperial-raid-orders.mjs';
import {STAFF_OFFICE_ACCOUNT_ID} from './organisation-keys.mjs';
import {WAR_BLOCK_MS,warPartyKey} from '../control-panel/public/war-exchange-policy.mjs';
const fail=message=>{throw Object.assign(Error(message),{status:409});};
export const raidWarId=chainId=>{const h=createHash('sha256').update('imperial-raid-war:'+chainId).digest('hex');return h.slice(0,8)+'-'+h.slice(8,12)+'-5'+h.slice(13,16)+'-8'+h.slice(17,20)+'-'+h.slice(20,32);};
const reference=(warId,purpose)=>raidWarId(warId+':'+purpose);
const warTables=['jarvis_war_calendar_guard','jarvis_war_proposals','jarvis_war_slots','jarvis_war_rosters','jarvis_war_history','jarvis_war_campaigns','jarvis_war_roster_keys','jarvis_events','jarvis_event_history'];

// This automates inputs to the existing War Exchange records and shared launch
// commit path. It does not introduce another campaign/capture/settlement engine.
export function createImperialRaidWar(central,bank,{clock=Date.now,verifyStorage,readState=readGameNativeState,allowBlock=async(db,parties,block,now)=>!await paxBlocksWar(db,parties,block,now)}={}){
 const banking=atomicBankAccess(boardReadStore(central,central),bank,{verifyStorage,centralTables:['jarvis_imperial_raid_guard','jarvis_imperial_raid_orders','jarvis_imperial_raid_jobs','organisation_keys','site_clans','site_clan_charters','site_claim_registry'],bankTables:warTables});
 async function launch(_job,payload){
  await banking.ready();return central.transaction(async raw=>{
   const tx=boardReadStore(raw,central);tx.readSnapshot=undefined;await lockImperialRaidGuard(tx);
   const row=await tx.first('SELECT * FROM jarvis_imperial_raid_orders WHERE id=? FOR UPDATE',[payload.orderId]);
   if(!row?.accepted_json)fail('A paid third-retaliation receipt is required.');
   const order=JSON.parse(row.accepted_json),b=banking.view(tx),warId=raidWarId(order.chainId);
   if(order.retaliationLevel!==3||payload.chainId!==order.chainId||payload.orderingClanId!==order.orderingClanId||payload.targetClanId!==order.targetClanId)fail('The original retaliation chain changed.');
   const key=await tx.first("SELECT id FROM organisation_keys WHERE id=? AND account_id=? AND key_type='entity-state' AND scope_id=? AND revoked_at IS NULL",[order.receiptKeyId,STAFF_OFFICE_ACCOUNT_ID,'state:imperial-raid:'+row.id]);
   const payment=await b.first('SELECT o.*,a.system_key target_system_key FROM pb_orders o JOIN pb_accounts a ON a.id=o.target_id WHERE o.id=?',[order.bankOrderId]);
   if(!key||!payment||payment.state!=='posted'||payment.id!==row.id||payment.actor_id!==row.actor_id||String(payment.source_id)!==order.sourceAccountId||String(payment.amount_minor)!==order.feeMinor||payment.fingerprint!==order.inputHash||payment.target_system_key!=='sys_tax_treasury')fail('The original paid JARVIS raid receipt requires reconciliation.');
   if(row.war_campaign_id){
    const recorded=await b.first('SELECT snapshot_json FROM jarvis_war_campaigns WHERE id=?',[row.war_campaign_id]);
    const campaign=recorded&&JSON.parse(recorded.snapshot_json);
    if(row.war_campaign_id!==warId||campaign?.raidEscalation?.orderId!==row.id||campaign.raidEscalation.chainId!==order.chainId||campaign.raidEscalation.receiptKeyId!==order.receiptKeyId)fail('The original escalation campaign requires reconciliation.');
    return {done:true,warId,replayed:true};
   }
   if(row.started_at===null||!['started','completed','failed'].includes(row.state))fail('A real started third retaliation is required; neutral raids cannot start wars.');
   await lockWarCalendar(b);
   for(const id of [order.orderingClanId,order.targetClanId].sort())await tx.first('SELECT id FROM site_clans WHERE id=? FOR UPDATE',[id]);
   const state=await readState(tx,{clock}),parties=[order.orderingClanId,order.targetClanId].map(id=>{const clan=state.clans.find(c=>c.id===id&&c.lifecycle==='active');if(!clan)fail('An escalation clan is no longer active.');return {kind:'clan',id,name:clan.name};});
   const now=clock(),block={startsAt:now,endsAt:now+WAR_BLOCK_MS};
   if(!await allowBlock(tx,parties,block,now))fail('The original war rules currently protect this calendar block.');
   const marker={orderId:row.id,chainId:order.chainId,receiptKeyId:order.receiptKeyId},charters=await tx.query('SELECT clan_id,key_id FROM site_clan_charters ORDER BY clan_id LIMIT 501');
   if(charters.length>500)fail('The charter register requires reconciliation.');
   const snapshot=buildClanCampaignSnapshot(state,parties,charters,{}, {},[],{raidEscalation:marker});
   for(const party of parties){
    if(await b.first("SELECT p.id FROM jarvis_war_proposals p JOIN jarvis_war_slots s ON s.proposal_id=p.id WHERE p.state='scheduled' AND s.party_key=? AND s.starts_at<? AND s.ends_at>? LIMIT 1",[warPartyKey(party),block.endsAt,block.startsAt]))fail('A participating clan already has a scheduled war in this block.');
   }
   if(await b.first('SELECT id FROM jarvis_war_proposals WHERE id=?',[warId]))fail('An incomplete original escalation proposal requires reconciliation.');
   const title='Imperial raid escalation',message='Automatic declaration after the third actual retaliation. Original paid order '+row.id+'.';
   await b.query("INSERT INTO jarvis_war_proposals(id,request_id,actor_id,scope_kind,scope_id,mode,title,message,parties_json,state,revision,calendar_event_id,created_at,updated_at) VALUES(?,?,?,'clan',?,'clan',?,?,?,'scheduled',1,NULL,?,?)",[warId,warId,STAFF_OFFICE_ACCOUNT_ID,order.orderingClanId,title,message,JSON.stringify(parties),now,now]);
   const rosters={};
   for(const team of snapshot.teams){
    const party=warPartyKey(team.party),selection=team.roster.map(m=>m.uuid);rosters[party]=selection;
    await b.query('INSERT INTO jarvis_war_slots VALUES(?,?,?,?,?,?,?)',[warId,party,block.startsAt,block.endsAt,STAFF_OFFICE_ACCOUNT_ID,reference(warId,'slot:'+party),now]);
    await b.query('INSERT INTO jarvis_war_rosters VALUES(?,?,?,?,?,?)',[warId,party,JSON.stringify(selection),STAFF_OFFICE_ACCOUNT_ID,reference(warId,'roster:'+party),now]);
   }
   const event=eventInput({kind:'clan',scopeId:order.orderingClanId,requestId:reference(warId,'calendar'),title,description:message,...block,confirmed:true});
   const calendar=await createRealmEventRecord(b,{id:STAFF_OFFICE_ACCOUNT_ID},event,now);
   await b.query('UPDATE jarvis_war_proposals SET calendar_event_id=? WHERE id=?',[calendar.eventId,warId]);
   await b.query('INSERT INTO jarvis_war_history VALUES(?,?,?,?,?,?)',[reference(warId,'origin'),warId,STAFF_OFFICE_ACCOUNT_ID,'raid-escalation',JSON.stringify({...marker,systemAutomation:true,manualConsent:false,rosters}),now]);
   const result=await launchVerifiedWarCampaign(b,{id:warId,mode:'clan',state:'scheduled',parties,block,rosters},snapshot,now,STAFF_OFFICE_ACCOUNT_ID,{automatic:true});
   // Same MySQL transaction as the ORIGINAL campaign records: neutral outcomes
   // cannot race a launch and refund a war whose service was already delivered.
   await tx.query('UPDATE jarvis_imperial_raid_orders SET war_campaign_id=?,updated_at=? WHERE id=?',[warId,now,row.id]);
   return {done:true,warId:result.warId,replayed:false};
  });
 }
 return {launch};
}
