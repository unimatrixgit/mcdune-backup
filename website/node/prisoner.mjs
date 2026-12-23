import {gameAuthorized,json,validUuid} from './game-link.mjs';
export const WEEK=604800000;
export const SCHEMA='CREATE TABLE IF NOT EXISTS dune_jail (player CHAR(36) PRIMARY KEY, actor CHAR(36) NOT NULL, reason VARCHAR(500) NOT NULL, started BIGINT NOT NULL, until_ms BIGINT NOT NULL) ENGINE=InnoDB';
export function phase(row,now){return !row?'FREE':Number(row.until_ms)>now?'PRISONER':'RESELECT';}
export async function status(db,id,lock=false){
 const rows=await db.query('SELECT until_ms FROM dune_jail WHERE player=?'+(lock?' FOR UPDATE':''),[id]);
 return phase(rows[0],Date.now());
}
export async function jail(request,db,settings){
 if(request.method!=='POST'||!gameAuthorized(request,{GAME_LINK_SECRET:settings.DUNE_JAIL_SECRET}))return json({},403);
 const data=await request.json().catch(()=>null);
 if(!validUuid(data?.uuid))return json({},400);
 if(data.action==='sentence'){
  if(!validUuid(data.actor)||data.actor===data.uuid||typeof data.reason!=='string'||data.reason.trim().length<5||data.reason.length>500)return json({},400);
  const now=Date.now();
  await db.transaction(async tx=>{
   if(await status(tx,data.uuid,true)!=='FREE')throw Error('Existing sentence');
   await tx.query('INSERT INTO dune_jail(player,actor,reason,started,until_ms) VALUES(?,?,?,?,?)',[data.uuid,data.actor,data.reason,now,now+WEEK]);
  });
 }else if(data.action!=='status')return json({},400);
 return json({state:await status(db,data.uuid)});
}
