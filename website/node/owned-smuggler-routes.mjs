import {boardReadStore} from './board-deed-source.mjs';
import {clanDeedAuthority} from './clan-deeds.mjs';
import {readCompanyDeed} from './company-deeds.mjs';
import {tradeWorld} from '../control-panel/public/world-trade-policy.mjs';
import {BankError} from './postbank-service.mjs';
const fail=(message,status=409)=>{throw new BankError(message,status);};
const ref=value=>value&&['clan','company'].includes(value.kind)&&typeof value.id==='string'&&/^[a-f0-9]{8}(?:-[a-f0-9]{4}){3}-[a-f0-9]{12}$/i.test(value.id);
export function createOwnedSmugglerRoutes(db,{resolve,clock=Date.now}){
 async function home(store,user,item){
  if(!ref(item))fail('Choose a registered clan or company.',400);
  let name;
  if(item.kind==='clan'){const p=await clanDeedAuthority(store,user.id,item.id);if(!p.isOwner||!p.canManage)fail('Only your own active clan Home Blocks are available.',403);name=p.deed.clan.name;}
  else{let d;try{d=await readCompanyDeed(store,item.id);}catch(error){if([403,404,409].includes(error.status))fail('The current company deed requires review.',error.status);throw error;}if(d.company.status!=='active'||d.company.owner_account_id!==user.id)fail('Only your own active company Home Blocks are available.',403);name=d.company.name;}
  const row=await store.first('SELECT revision,snapshot_json FROM site_claim_registry WHERE organisation_kind=? AND organisation_id=?',[item.kind,item.id]);
  const snapshot=row?JSON.parse(row.snapshot_json):null,h=snapshot?.source==='minecraft'?snapshot.homeBlock:null;
  return {...item,name,homeBlockId:h?.id||null,claimRevision:Number(row?.revision||0),server:tradeWorld(h?.worldName),home:h};
 }
 function sourceProof(origin,input){
  const p=input.sourceLocation,h=origin.home,at=p?.position;
  if(!h||origin.server!==tradeWorld(input.sourceWorld))fail('Meet this organisation’s registered Home Block NPC on its own world.',403);
  if(p?.worldUuid!==h.worldUuid||!at||Object.keys(at).sort().join(',')!=='x,y,z'||!Object.values(at).every(Number.isFinite)||!Number.isSafeInteger(p.observedAt)||Math.abs(clock()-p.observedAt)>30000||['x','y','z'].reduce((n,k)=>n+(at[k]-h.position[k])**2,0)>100)fail('Reopen the Navigator beside the registered Home Block NPC.',403);
 }
 async function context(store,user,input,stage){
  let origin=null;if(stage!=='ready'){origin=await home(store,user,input.origin);sourceProof(origin,input);}
  const target=await home(store,user,input.target);
  if(!target.home||!target.server)fail('The destination has no registered game Home Block.');
  if(stage!=='ready'&&target.server===origin.server)fail('This Home Block is on your current world.');
  if(stage!=='quote'&&(target.homeBlockId!==input.targetHomeBlockId||target.claimRevision!==input.targetRevision||stage==='board'&&(origin.homeBlockId!==input.originHomeBlockId||origin.claimRevision!==input.originRevision)))fail('A Home Block changed. Reopen the Navigator.');
  return {origin,target};
 }
 async function list(user,input){
  const reader=boardReadStore(db,db),origin=await home(reader,user,input.origin);sourceProof(origin,input);
  const clans=await db.query('SELECT id FROM site_clans WHERE active=1 AND owner_id=? ORDER BY id',[user.id]),companies=await db.query("SELECT c.id FROM corrino_companies c JOIN site_company_deeds d ON d.company_id=c.id WHERE c.status='active' AND d.owner_account_id=? ORDER BY c.id",[user.id]);
  if(clans.length+companies.length>500)fail('Your owned organisation registry requires review.');
  const destinations=[];
  for(const item of [...clans.map(c=>({kind:'clan',id:c.id})),...companies.map(c=>({kind:'company',id:c.id}))]){try{const h=await home(reader,user,item),available=!!h.home&&!!h.server&&h.server!==origin.server;destinations.push({...h,available,reason:!h.home?'No registered Home Block.':h.server===origin.server?'Already on this world.':!h.server?'Unregistered destination world.':''});}catch(error){if(error.status!==403&&error.status!==404)throw error;}}
  return {origin,destinations};
 }
 async function withLock(user,input,stage,work){
  // Central changes nothing. Its deed/read locks remain held through the one
  // atomic bank reservation/posting transaction, avoiding distributed writes.
  return db.transaction(async tx=>{
   const reader=boardReadStore(tx,db);
   // Permission resolvers use readSnapshot; stay on this already held reader
   // instead of inheriting the pool method and opening another connection.
   reader.readSnapshot=async read=>read(reader);
   await tx.query('SELECT id FROM site_accounts WHERE id=? FOR SHARE',[user.id]);await tx.query('SELECT minecraft_uuid FROM site_game_links WHERE user_id=? FOR SHARE',[user.id]);
   await tx.query('SELECT version FROM site_character_choices WHERE user_id=? FOR SHARE',[user.id]);
   const selections=await tx.query('SELECT key_id FROM jarvis_house_selections WHERE account_id=? FOR SHARE',[user.id]);
   for(const id of [...new Set([user.keyId,...selections.map(r=>r.key_id)])].filter(Boolean).sort())await tx.query('SELECT id FROM organisation_keys WHERE id=? FOR SHARE',[id]);
   if([input.origin,input.target].some(r=>r?.kind==='clan')){await tx.query('SELECT id FROM site_clans WHERE active=1 ORDER BY id LIMIT 501 FOR SHARE');await tx.query('SELECT clan_id FROM site_clan_deeds ORDER BY clan_id LIMIT 501 FOR SHARE');await tx.query('SELECT user_id FROM site_clan_members WHERE user_id=? FOR SHARE',[user.id]);}
   for(const item of [input.origin,input.target].filter(ref).sort((a,b)=>(a.kind+a.id).localeCompare(b.kind+b.id))){
    if(item.kind==='company'){await tx.query('SELECT id FROM corrino_companies WHERE id=? FOR SHARE',[item.id]);await tx.query('SELECT company_id FROM site_company_deeds WHERE company_id=? FOR SHARE',[item.id]);await tx.query('SELECT user_id FROM site_company_members WHERE company_id=? AND user_id=? FOR SHARE',[item.id,user.id]);}
    await tx.query('SELECT revision FROM site_claim_registry WHERE organisation_kind=? AND organisation_id=? FOR SHARE',[item.kind,item.id]);
   }
   // Start no consistent read until every relevant row is locked. Under MySQL
   // REPEATABLE READ, resolving first would freeze a pre-lock deed/key snapshot.
   const fresh=await resolve(input.uuid,reader);if(!fresh||fresh.id!==user.id)fail('Your linked character changed.',403);
   return work(await context(reader,fresh,input,stage),fresh,reader);
  });
 }
 return {list,quote:(user,input)=>context(boardReadStore(db,db),user,input,'quote'),withLock};
}
