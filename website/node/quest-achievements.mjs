import {QUEST_DEFINITIONS,xpAtLevel} from './progression-definitions.mjs';
import {QUEST_AWARDS} from './recognition.mjs';
import {nativeSyncChange} from './native-sync-outbox.mjs';
const core=QUEST_DEFINITIONS.filter(d=>!d.optional&&!d.prologue&&/^[a-i]$/.test(d.branch));
const branches=[...new Set(core.map(d=>d.branch))];
const known=new Set(QUEST_DEFINITIONS.map(d=>d.id));
export function questAchievementKeys(rows,{capReached=false}={}){
 if(capReached)return QUEST_AWARDS.map(a=>a.key);
 const completed=new Set(rows.filter(r=>known.has(r.definition_id)&&r.reason==='verified-objective').map(r=>r.definition_id));
 const arcs=branches.filter(b=>core.filter(d=>d.branch===b).every(d=>completed.has(d.id))).length;
 const counts={quests:completed.size,arcs,full:Number(arcs===branches.length)};
 return QUEST_AWARDS.filter(a=>counts[a.metric]>=a.threshold).map(a=>a.key);
}
export async function reconcileQuestAchievements(db,id,now=Date.now()){
 if(!db.questAchievementsEnabled)return [];
 const rows=await db.query("SELECT s.definition_id,h.details_json FROM jarvis_quest_states s JOIN jarvis_quest_claims c ON c.key_id=s.key_id AND c.account_id=s.account_id JOIN jarvis_progression_history h ON h.key_id=s.key_id AND h.account_id=s.account_id AND h.action='quest-claimed' WHERE s.account_id=?",[id]);
 const verified=rows.map(r=>{let reason;try{reason=JSON.parse(r.details_json).reason;}catch{}return {definition_id:r.definition_id,reason};});
 const seasons=await db.query("SELECT s.level_cap,s.curve_base,a.effective_xp FROM jarvis_progression_seasons s JOIN jarvis_progression_accounts a ON a.account_id=? WHERE s.state='active' AND s.starts_at<=? AND s.ends_at>?",[id,now,now]);
 const capReached=seasons.some(s=>Number(s.level_cap)>0&&Number(s.effective_xp)>=xpAtLevel(Number(s.level_cap),Number(s.curve_base)))||!!(await db.query("SELECT id FROM jarvis_progression_outbox WHERE account_id=? AND purpose='mandatory-completion' LIMIT 1",[id])).length;
 const keys=questAchievementKeys(verified,{capReached});
 const existing=new Set((await db.query('SELECT badge_key FROM website_badges WHERE user_id=?',[id])).map(r=>r.badge_key));
 const missing=keys.filter(k=>!existing.has(k));
 if(missing.length)await db.batch([...missing.map(k=>db.prepare('INSERT INTO website_badges(user_id,badge_key,earned_at) VALUES(?,?,?) ON CONFLICT(user_id,badge_key) DO UPDATE SET user_id=excluded.user_id').bind(id,k,now)),nativeSyncChange(db,now)]);
 return keys;
}

// Paginated historical reconciliation uses only accounts with actual progression evidence.
export async function reconcileHistoricalQuestAchievements(db,{now=Date.now(),pageSize=100}={}){
 let after='',checked=0;for(;;){const rows=await db.query("SELECT account_id FROM (SELECT account_id FROM jarvis_quest_claims UNION SELECT account_id FROM jarvis_progression_accounts) p WHERE account_id>? ORDER BY account_id LIMIT "+pageSize,[after]);if(!rows.length)return {checked};for(const row of rows){await reconcileQuestAchievements(db,row.account_id,now);after=row.account_id;checked++;}if(rows.length<pageSize)return {checked};}
}
