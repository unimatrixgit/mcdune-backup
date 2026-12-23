import {officeAuthority} from './political-decisions.mjs';
import {boardReadStore} from './board-deed-source.mjs';
import {STAFF_OFFICE_ACCOUNT_ID} from './organisation-keys.mjs';
import {politicalDecision} from '../control-panel/public/political-decision-policy.mjs';
import {TRADE_WORLDS} from '../control-panel/public/world-trade-policy.mjs';
export async function currentGuildSurcharge(base,now=Date.now()){
 if(!base?.politicalDecisionsEnabled)return 0;
 const db=boardReadStore(base,base),row=await db.first("SELECT d.*,k.id verified_key FROM jarvis_political_decisions d LEFT JOIN organisation_keys k ON k.id=d.key_id AND k.account_id=? AND k.key_type='entity-state' AND k.scope_id=CONCAT('state:political-decision:',d.request_id) AND k.revoked_at IS NULL AND (k.expires_at IS NULL OR k.expires_at>?) WHERE d.decision_id='SG-05' ORDER BY d.created_at DESC,d.request_id DESC LIMIT 1",[STAFF_OFFICE_ACCOUNT_ID,now]);
 if(!row?.verified_key||row.office_key!=='spacing_guild'||Number(row.created_at)>now||Number(row.expires_at)!==Number(row.created_at)+7*86400000||Number(row.expires_at)<=now)return 0;
 const payload=JSON.parse(row.payload_json);if(Object.keys(payload).join(',')!=='percent'||!Number.isInteger(payload.percent)||payload.percent<0||payload.percent>5)return 0;
 const holder=await officeAuthority(db,{office:'spacing_guild'},{id:row.actor_id},now);return holder?.termId===row.term_id?payload.percent:0;
}
export async function currentGuildDiscount(base,house,now=Date.now()){
 if(!base?.politicalDecisionsEnabled||!TRADE_WORLDS.some(w=>w.house===house))return 0;
 const db=boardReadStore(base,base);let discount=0;
 for(const id of ['SG-02','SG-07']){
  const d=politicalDecision(id),row=await db.first("SELECT d.*,k.id verified_key FROM jarvis_political_decisions d LEFT JOIN organisation_keys k ON k.id=d.key_id AND k.account_id=? AND k.key_type='entity-state' AND k.scope_id=CONCAT('state:political-decision:',d.request_id) AND k.revoked_at IS NULL AND (k.expires_at IS NULL OR k.expires_at>?) WHERE d.decision_id=? ORDER BY d.created_at DESC,d.request_id DESC LIMIT 1",[STAFF_OFFICE_ACCOUNT_ID,now,id]);
  if(!row?.verified_key||row.office_key!=='spacing_guild'||Number(row.created_at)>now||Number(row.expires_at)!==Number(row.created_at)+d.durationMs||Number(row.expires_at)<=now)continue;
  const payload=JSON.parse(row.payload_json);if(Object.keys(payload).sort().join(',')!=='house,percent'||payload.house!==house||payload.percent!==d.discountPercent)continue;
  const holder=await officeAuthority(db,{office:'spacing_guild'},{id:row.actor_id},now);if(holder?.termId===row.term_id)discount=Math.max(discount,payload.percent);
 }return discount;
}

export function standardGuildFare(base,percent,reduction){
 if(!Number.isSafeInteger(base)||base<1||base>100000000||
    !Number.isInteger(percent)||percent<0||percent>5||
    !Number.isInteger(reduction)||reduction<0||reduction>25)return null;
 return Math.min(100000000,Math.max(1,Math.ceil(base*(100+percent)*(100-reduction)/10000)));
}
