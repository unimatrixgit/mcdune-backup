import {parseSmugglerDelivery} from './smuggler-delivery-evidence.mjs';

// One actual accepted-and-paid native bounty may satisfy only one of these
// two contract missions. Keep all historical quest starts in the allocation,
// so a later claim or affiliation change cannot reuse the earlier contract.
export async function derivePOLContractMissions(store,actor,input,activity){
 const metrics=['pol-sabotage','pol-interdiction','pol-discreet-logistics'];for(const metric of metrics)activity.totals.delete(metric);
 const rows=await store.query("SELECT s.definition_id,s.started_at FROM jarvis_pol_quest_states s JOIN organisation_keys k ON k.id=s.key_id AND k.account_id=s.account_id AND k.revoked_at IS NULL WHERE s.account_id=? AND s.season_id=? AND s.definition_id IN ('POL-HARKONNEN-02','POL-CLAN-02','POL-COMPANY-03') ORDER BY s.started_at,s.definition_id",[actor.id,input.seasonId]);if(!rows.length)return;
 const house=(await store.query('SELECT faction FROM site_character_choices WHERE user_id=? AND minecraft_uuid=?',[actor.id,input.minecraftUuid]))[0]?.faction;
 const clan=(await store.query('SELECT m.clan_id FROM site_clan_members m JOIN site_clans c ON c.id=m.clan_id AND c.active=1 WHERE m.user_id=? LIMIT 1',[actor.id])).length>0;
 const company=(await store.query("SELECT c.id FROM corrino_companies c LEFT JOIN site_company_members m ON m.company_id=c.id WHERE c.status='active' AND (m.user_id=? OR c.ceo_account_id=?) LIMIT 1",[actor.id,actor.id])).length>0;
 const assignments=new Set(),bounty=rows.filter(r=>r.definition_id!=='POL-COMPANY-03');for(const receipt of [...(activity.bountyContracts||[])].sort((a,b)=>a.acceptedAt-b.acceptedAt||a.source.localeCompare(b.source))){const task=bounty.find(r=>!assignments.has(r.definition_id)&&Number(r.started_at)<=receipt.acceptedAt);if(!task)continue;assignments.add(task.definition_id);if(task.definition_id==='POL-HARKONNEN-02'&&house==='harkonnen')activity.totals.set('pol-sabotage',1);if(task.definition_id==='POL-CLAN-02'&&clan)activity.totals.set('pol-interdiction',1);}
 const logistics=rows.find(r=>r.definition_id==='POL-COMPANY-03');if(company&&logistics&&(activity.smugglerDeliveries||[]).some(r=>{const d=parseSmugglerDelivery(r.reference);return d?.startedAt!=null&&d.startedAt>=Number(logistics.started_at)&&d.startedAt<=r.occurredAt&&r.occurredAt-d.startedAt<=30*60000+30000;}))activity.totals.set('pol-discreet-logistics',1);
}
