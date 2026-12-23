import {randomUUID} from 'node:crypto';
import {gameAuthorized,json,validUuid} from './game-link.mjs';
import {HOUSE_MENTATS,MENTAT_NAMES,systemPortrait} from '../control-panel/public/cp-v2/cp-v2-mentat-portraits.mjs';
export const HOUSES=Object.freeze([
 {id:'atreides',name:'Aerdrecht',seal:'house-aerdrecht-v1.png'},
 {id:'harkonnen',name:'Harkveen',seal:'house-harkveen-v1.png'},
 {id:'corrino',name:'Korenholt',seal:'house-korenholt-v1.png'},
 {id:'ordos',name:'Oordwijk',seal:'house-oordwijk-v1.png'},
 {id:'fremen',name:'Vrijduin',seal:'house-vrijduin-v1.png'}
]);
export const HOUSE_SELECTION_SCHEMA=`CREATE TABLE IF NOT EXISTS jarvis_house_selections(key_id CHAR(36) PRIMARY KEY,account_id CHAR(36) NOT NULL,minecraft_uuid CHAR(36) NOT NULL,faction VARCHAR(24) NOT NULL,version INTEGER NOT NULL,request_id CHAR(36) NOT NULL,created_at BIGINT NOT NULL,UNIQUE KEY house_request(account_id,request_id),UNIQUE KEY house_revision(account_id,version)) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4`;
const fail=(message,status=409)=>{throw Object.assign(Error(message),{status});};
export function createHouseSelection(db,keys,{jailStatus=null,readBriefing=null,allowChange=false,source='lobby-house-selector'}={}){
 const first=async(store,sql,args=[])=>store.first?store.first(sql,args):(await store.query(sql,args))[0]||null;
 async function actor(store,uuid,lock=false){
  const rows=await store.query('SELECT a.id,a.username,a.display_name,a.role,a.password_hash FROM site_accounts a JOIN site_game_links l ON l.user_id=a.id WHERE l.minecraft_uuid=?'+(lock?' FOR UPDATE':''),[uuid]);
  if(rows.length!==1||['system_account','official','memorial'].includes(rows[0].role)||String(rows[0].password_hash).startsWith('!'))fail('Link an active personal website account first.',403);
  return rows[0];
 }
 async function read(uuid){
  const user=await actor(db,uuid),choice=await first(db,'SELECT faction,version,minecraft_uuid FROM site_character_choices WHERE user_id=?',[user.id]);
  const custody=jailStatus?await jailStatus(db,uuid):'FREE';
  if(custody!=='FREE')return {ok:true,selection:null,keyId:null,version:Number(choice?.version||0),choices:custody==='RESELECT'?HOUSES:[],race:custody==='PRISONER'?'PRISONER':null,homeWorld:custody==='PRISONER'?'salusa_secundus':null};
  const selection=choice?.minecraft_uuid===uuid&&HOUSES.some(h=>h.id===choice.faction)?choice.faction:null;
  const house=HOUSES.find(h=>h.id===selection),mentor=house?HOUSE_MENTATS[house.id]:null;
  const receipt=selection?await first(db,'SELECT h.key_id FROM jarvis_house_selections h JOIN organisation_keys k ON k.id=h.key_id WHERE h.account_id=? AND h.minecraft_uuid=? AND h.version=? AND h.faction=? AND k.revoked_at IS NULL',[user.id,uuid,Number(choice.version),selection]):null;
  let briefing=null;try{if(readBriefing)briefing=await readBriefing(user);}catch{}
  return {ok:true,choices:HOUSES,selection,version:Number(choice?.version||0),keyId:receipt?.key_id||null,mentat:mentor?{username:mentor,name:MENTAT_NAMES[mentor],...systemPortrait(mentor)}:null,briefing};
 }
 async function choose(input,{expectedAccountId=null}={}){
  if(!validUuid(input.uuid)||!validUuid(input.requestId)||!HOUSES.some(h=>h.id===input.faction)||input.confirmed!==true||!Number.isSafeInteger(input.version)||input.version<0)fail('Choose and confirm a House.',400);
  const user=await actor(db,input.uuid);
  if(expectedAccountId!==null&&user.id!==expectedAccountId)fail('Your Minecraft account link changed.',409);
  const replay=await first(db,'SELECT key_id,faction,minecraft_uuid,version FROM jarvis_house_selections WHERE account_id=? AND request_id=?',[user.id,input.requestId]);
  if(replay){if(replay.faction!==input.faction||replay.minecraft_uuid!==input.uuid||Number(replay.version)!==input.version+1)fail('Selection request conflict.');return read(input.uuid);}
  const grant=await keys.issue({accountId:user.id,keyType:'character-allegiance',scopeId:`house:${input.uuid}:v${input.version+1}`,authorize:async(tx,{keyId})=>{
   const fresh=await actor(tx,input.uuid,true);if(fresh.id!==user.id||expectedAccountId!==null&&fresh.id!==expectedAccountId)fail('Your Minecraft account link changed.',409);
   const current=await first(tx,'SELECT faction,version,minecraft_uuid FROM site_character_choices WHERE user_id=? FOR UPDATE',[user.id]);
   if(Number(current?.version||0)!==input.version)fail('Your House changed. Reopen the selector.');
   // The in-game selector is an initial choice, not a faction-switch exploit.
   const custody=jailStatus?await jailStatus(tx,input.uuid,true):'FREE';
   if(custody==='PRISONER')fail('Your sentence on Salusa Secundus is active.',403);
   if(custody==='RESELECT')await tx.query('DELETE FROM dune_jail WHERE player=?',[input.uuid]);
   if(custody!=='RESELECT'&&!allowChange&&current?.minecraft_uuid===input.uuid&&HOUSES.some(h=>h.id===current.faction)&&current.faction!==input.faction)fail('Your House is already chosen. Use the authorised change process.');
   const now=Date.now();
   if(current)await tx.query('UPDATE site_character_choices SET faction=?,minecraft_uuid=?,version=?,updated_at=? WHERE user_id=?',[input.faction,input.uuid,input.version+1,now,user.id]);
   else await tx.query('INSERT INTO site_character_choices(user_id,minecraft_uuid,faction,version,updated_at) VALUES(?,?,?,?,?)',[user.id,input.uuid,input.faction,1,now]);
   await tx.query('INSERT INTO jarvis_house_selections(key_id,account_id,minecraft_uuid,faction,version,request_id,created_at) VALUES(?,?,?,?,?,?,?)',[keyId,user.id,input.uuid,input.faction,input.version+1,input.requestId,now]);
   await tx.query('INSERT INTO account_audit(id,actor_id,action,details,created_at) VALUES(?,?,?,?,?)',[randomUUID(),user.id,'jarvis-house-selected',JSON.stringify({keyId,faction:input.faction,version:input.version+1,source}),now]);
  }});
  const result=await read(input.uuid);
  if(result.keyId!==grant.id||result.selection!==input.faction)fail('Selection changed. Reopen the selector.');
  return result;
 }
 return {read,choose};
}
export function createHouseSelectionAPI(db,keys,settings,options={}){
 const service=keys?createHouseSelection(db,keys,options):null;
 return async request=>{
  if(request.method!=='POST')return json({message:'Method not allowed'},405);
  if(!gameAuthorized(request,settings))return json({message:'Unauthorized'},401);
  if(new URL(request.url).search||!/^application\/json(?:;|$)/i.test(request.headers.get('content-type')||''))return json({message:'Invalid request'},400);
  if(!service)return json({message:'House service unavailable'},503);
  const text=await request.text();if(text.length>2048)return json({message:'Request too large'},413);
  let body;try{body=JSON.parse(text);}catch{return json({message:'Invalid JSON'},400);}
  if(!body||Array.isArray(body)||!['read','choose'].includes(body.action)||!validUuid(body.uuid)||Object.keys(body).some(k=>!(body.action==='read'?['action','uuid']:['action','uuid','faction','version','confirmed','requestId']).includes(k)))return json({message:'Invalid fields'},400);
  try{return json(await (body.action==='read'?service.read(body.uuid):service.choose(body)));}catch(error){if(error.status)return json({message:error.message},error.status);throw error;}
 };
}
