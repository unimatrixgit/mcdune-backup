import {randomUUID} from 'node:crypto';
import {levelForXP} from './progression-definitions.mjs';
export async function lockXPAccount(tx,id,now){
 await tx.query('INSERT INTO jarvis_progression_accounts(account_id,total_xp,effective_xp,level_no,version,updated_at) VALUES(?,0,0,1,1,?) ON DUPLICATE KEY UPDATE account_id=VALUES(account_id)',[id,now]);
 const row=await tx.first('SELECT * FROM jarvis_progression_accounts WHERE account_id=? FOR UPDATE',[id]);
 return {...row,totalXP:Number(row.total_xp),effectiveXP:Number(row.effective_xp),reserveXP:Number(row.total_xp)-Number(row.effective_xp)};
}
export async function readActiveXPSeason(tx,now,expected=null){
 const rows=await tx.query("SELECT * FROM jarvis_progression_seasons WHERE state='active' AND starts_at<=? AND ends_at>? FOR UPDATE",[now,now]);
 if(rows.length!==1||expected&&rows[0].season_id!==expected)throw Error('A single matching active season is required');return rows[0];
}
export async function saveXPAccount(tx,id,state,season,keyId,action,details,now){
 const level=levelForXP(state.effectiveXP,{base:Number(season.curve_base),cap:Number(season.level_cap)===0?null:Number(season.level_cap)});
 await tx.query('UPDATE jarvis_progression_accounts SET total_xp=?,effective_xp=?,level_no=?,version=version+1,updated_at=? WHERE account_id=?',[state.totalXP,state.effectiveXP,level,now,id]);
 await tx.query('INSERT INTO jarvis_progression_history(id,account_id,key_id,action,details_json,created_at) VALUES(?,?,?,?,?,?)',[randomUUID(),id,keyId,action,JSON.stringify({...details,seasonId:season.season_id,level,totalXP:state.totalXP,effectiveXP:state.effectiveXP,reserveXP:state.reserveXP}),now]);
 const purposes=[];
 for(const milestone of (Number(season.level_cap)===0?[]:[Math.max(1,Math.floor(Number(season.level_cap)/2)),Number(season.level_cap)]))if(Number(state.level_no)<milestone&&level>=milestone)purposes.push(['level-'+milestone,{level:milestone,sourceKey:keyId}]);
 if(Number(season.level_cap)>0&&level>=Number(season.level_cap))purposes.push(['mandatory-completion',{sourceKey:keyId}]);
 for(const [purpose,payload]of purposes)await tx.query("INSERT INTO jarvis_progression_outbox(id,account_id,season_id,purpose,payload_json,state,created_at) VALUES(?,?,?,?,?,'queued',?) ON DUPLICATE KEY UPDATE purpose=VALUES(purpose)",[randomUUID(),id,season.season_id,purpose,JSON.stringify(payload),now]);
}
