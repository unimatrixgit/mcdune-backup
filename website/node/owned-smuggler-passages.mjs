import {createHash} from 'node:crypto';
import {BankError} from './postbank-service.mjs';
import {passageView} from './guild-route-bindings.mjs';
import {tradeWorld} from '../control-panel/public/world-trade-policy.mjs';
const fail=(message,status=409)=>{throw new BankError(message,status);};
const hash=value=>createHash('sha256').update(JSON.stringify(value)).digest('hex');
export function createOwnedSmugglerPassages(bank,routes,{resolve,clock,price,ledger,expire,readyForTravel,authorityForStore=null}){
 const reference=h=>({kind:h.kind,id:h.id,homeBlockId:h.homeBlockId,claimRevision:h.claimRevision});
 const home=h=>({kind:h.kind,id:h.id,homeBlockId:h.homeBlockId,revision:h.claimRevision,worldUuid:h.home.worldUuid,worldName:h.home.worldName,position:h.home.position});
 const ticket=(r,b)=>({ok:true,schema:1,...passageView(r),smuggler:true,paid:r.state==='arrived',...(r.state==='expired'?{cancelled:true}:{}),home:b.home});
 const identity=async uuid=>{const u=await resolve(uuid);if(!u)fail('Link an active character first.',403);return u;};
 const binding=input=>[input.uuid,input.sourceWorld,input.origin,input.target,input.originHomeBlockId,input.originRevision,input.targetHomeBlockId,input.targetRevision,input.keyId,input.version,input.fareMinor];
 async function lookup(tx,id,user,server=null,lock=false){
  const r=await tx.first('SELECT * FROM pb_guild_passages WHERE id=?'+(lock?' FOR UPDATE':''),[id]);
  const marker=await tx.first("SELECT * FROM pb_guild_route_bindings WHERE id=? AND route_kind='owned-home'"+(lock?' FOR UPDATE':''),[id]);
  if(!r||!marker||r.actor_id!==user.id||(user.uuid&&r.minecraft_uuid!==user.uuid)||(server&&r.destination!==tradeWorld(server)))fail('This Home Block passage is unavailable.',404);
  return {r,marker,b:JSON.parse(marker.binding_json)};
 }
 async function list(input){await expire();const user=await identity(input.uuid),result=await routes.list(user,input),ready=await readyForTravel(user,input.uuid);return {ok:true,schema:1,destinations:result.destinations.map(({home,...h})=>({...h,fareMinor:price,available:h.available&&ready,reason:!ready?'Complete your House Prologue first.':h.reason}))};}
 async function quote(input){await expire();const user=await identity(input.uuid),ctx=await routes.quote(user,input);if(!await readyForTravel(user,input.uuid))fail('Complete your House Prologue before first passage.',403);return {ok:true,schema:1,origin:reference(ctx.origin),target:reference(ctx.target),keyId:user.keyId,version:user.version,fareMinor:price,affordable:!!await ledger.funds(bank,user,price),expiresAt:clock()+60000};}
 async function board(input){
  await expire();const user=await identity(input.uuid),fingerprint=hash([user.id,...binding(input)]);
  const prior=await bank.first('SELECT * FROM pb_guild_passages WHERE id=?',[input.requestId]);
  if(prior){const saved=await lookup(bank,input.requestId,{...user,uuid:input.uuid});if(prior.fingerprint!==fingerprint)fail('This passage reference was already used.');return {...ticket(saved.r,saved.b),replayed:true};}
  if(user.keyId!==input.keyId||user.version!==input.version||input.fareMinor!==price||input.confirmed!==true)fail('Your House key or smuggler fare changed. Reopen the Navigator.');
  if(!await readyForTravel(user,input.uuid))fail('Complete your House Prologue before first passage.',403);
  return routes.withLock(user,input,'board',async(ctx,fresh,reader)=>bank.transaction(async tx=>{
   const previous=await tx.first('SELECT * FROM pb_guild_passages WHERE id=? FOR UPDATE',[input.requestId]);
   if(previous){const saved=await lookup(tx,input.requestId,{...fresh,uuid:input.uuid});if(previous.fingerprint!==fingerprint)fail('This passage reference was already used.');return {...ticket(saved.r,saved.b),replayed:true};}
   if(fresh.keyId!==input.keyId||fresh.version!==input.version)fail('Your House key changed.',403);
   const r=await ledger.reserve(tx,input,fresh,{price,fingerprint,destination:ctx.target.server,expiresAt:clock()+120000,permitKey:fresh.keyId,...(authorityForStore?{authorise:authorityForStore(reader)}:{})});
   const b={origin:reference(ctx.origin),target:reference(ctx.target),home:home(ctx.target)};
   await tx.query("INSERT INTO pb_guild_route_bindings(id,route_kind,source_world,binding_json,created_at) VALUES(?,'owned-home',?,?,?)",[r.id,input.sourceWorld,JSON.stringify(b),clock()]);return ticket(r,b);
  }));
 }
 async function arrive(input){await expire();const user=await identity(input.uuid);const rows=await bank.query("SELECT p.* FROM pb_guild_passages p JOIN pb_guild_route_bindings b ON b.id=p.id AND b.route_kind='owned-home' WHERE p.actor_id=? AND p.minecraft_uuid=? AND p.destination=? AND (p.state='pending' OR p.state='arrived') AND b.delivered_at IS NULL ORDER BY p.created_at,p.id LIMIT 1",[user.id,input.uuid,tradeWorld(input.server)]);if(!rows.length)return {ok:true,schema:1,ticket:null};const saved=await lookup(bank,rows[0].id,{...user,uuid:input.uuid},input.server);return {ok:true,schema:1,ticket:ticket(saved.r,saved.b)};}
 async function ready(input){
  await expire();const user=await identity(input.uuid),saved=await lookup(bank,input.requestId,{...user,uuid:input.uuid},input.server);
  if(saved.r.state==='expired')return {ok:true,schema:1,requestId:input.requestId,state:'expired',paid:false,cancelled:true};
  if(saved.r.state==='pending'&&!await readyForTravel(user,input.uuid))fail('Complete your House Prologue before first passage.',403);
  const proof={uuid:input.uuid,target:saved.b.target,targetHomeBlockId:saved.b.home.homeBlockId,targetRevision:saved.b.home.revision};
  try{return await routes.withLock(user,proof,'ready',async(ctx,fresh,reader)=>bank.transaction(async tx=>{
   const current=await lookup(tx,input.requestId,{...fresh,uuid:input.uuid},input.server,true),r=current.r;
   if(hash(home(ctx.target))!==hash(current.b.home))fail('The registered destination changed.');
   if(r.state==='arrived')return {...ticket(r,current.b),replayed:true};
   if(r.state!=='pending')return {ok:true,schema:1,requestId:r.id,state:r.state,cancelled:r.state==='expired',paid:false};
   if(Number(r.expires_at)<=clock()){await ledger.release(tx,r);return {ok:true,schema:1,requestId:r.id,state:'expired',paid:false,cancelled:true};}
   if(fresh.keyId!==r.house_key||fresh.version!==Number(r.house_version))fail('Your House key changed.',403);
   await ledger.settle(tx,r,fresh,true,authorityForStore?authorityForStore(reader):undefined);return ticket(r,current.b);
  }));}catch(error){if(saved.r.state==='arrived'&&error instanceof BankError)return {ok:false,schema:1,requestId:input.requestId,state:'review',paid:true,needsReview:true,message:'Your paid passage needs destination review. Keep the original reference.'};throw error;}
 }
 async function delivered(input){
  const user=await identity(input.uuid);return bank.transaction(async tx=>{
   const {r,marker,b}=await lookup(tx,input.requestId,{...user,uuid:input.uuid},input.server,true),receipt=hash([input.requestId,input.arrivedAt,input.arrival]);
   if(marker.delivered_at!=null){if(b.deliveryReceipt!==receipt)fail('Arrival receipt reference conflict.');return {ok:true,schema:1,requestId:r.id,delivered:true,replayed:true};}
   const at=input.arrival?.position;
   if(r.state!=='arrived'||input.arrival?.worldUuid!==b.home.worldUuid||!Number.isSafeInteger(input.arrivedAt)||input.arrivedAt<Number(r.arrived_at)-5000||input.arrivedAt>clock()+10000||!at||!['x','y','z'].every(k=>Number.isFinite(at[k]))||['x','y','z'].reduce((n,k)=>n+(at[k]-b.home.position[k])**2,0)>9)fail('A matching native Home Block arrival is required.');
   b.deliveryReceipt=receipt;await tx.query('UPDATE pb_guild_route_bindings SET delivered_at=?,binding_json=? WHERE id=? AND delivered_at IS NULL',[input.arrivedAt,JSON.stringify(b),r.id]);await tx.query("UPDATE pb_guild_passages SET reported_at=? WHERE id=? AND state='arrived'",[clock(),r.id]);return {ok:true,schema:1,requestId:r.id,delivered:true};
  });
 }
 return {home_list:list,home_quote:quote,home_board:board,home_arrive:arrive,home_ready:ready,home_delivered:delivered};
}
