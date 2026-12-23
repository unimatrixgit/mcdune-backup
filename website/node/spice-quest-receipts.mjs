import {createPOLActivityEvents} from './pol-activity-events.mjs';

// The ordinary activity-key adapter owns quest evidence; a quote never counts.
export function createSpiceQuestReceipts(db,bank,keys,{clock=Date.now}={}){
 if(!bank||!keys)return null;
 async function paid(id){
  const sale=await bank.first('SELECT * FROM pb_spice_sales WHERE id=?',[id]);
  const order=await bank.first('SELECT * FROM pb_orders WHERE id=?',[id]);
  if(!sale||!order||order.state!=='posted'||order.mode!=='spice'||order.actor_id!==sale.actor_id||order.fingerprint!==sale.fingerprint||BigInt(order.amount_minor)<=0n||!['guild','smuggler'].includes(sale.channel))return null;
  const source=await bank.first('SELECT system_key FROM pb_accounts WHERE id=?',[order.source_id]);
  return source?.system_key==='sys_payroll_po'?{...sale,posted_at:Number(order.posted_at)}:null;
 }
 const authorize=(channel,metric)=>async(actor,p)=>{
  const sale=await paid(p.eventId);
  return !!sale&&actor.id===p.accountId&&sale.actor_id===p.accountId&&sale.player_uuid===p.minecraftUuid&&sale.channel===channel&&p.metric===metric&&p.quantity===Number(sale.quantity)&&p.occurredAt===sale.posted_at&&p.reference==='spice-sale:'+channel+':'+sale.id;
 };
 const contraband=db.polActivityEventsEnabled?createPOLActivityEvents(db,keys,{clock,authorizeProducer:authorize('smuggler','pol-repeat-smuggling')}):null;
 return async(user,{requestId,uuid})=>{
  const sale=await paid(requestId);
  if(!sale||sale.actor_id!==user.id||sale.player_uuid!==uuid)throw Error('A posted native spice sale is required for quest progress.');
  // Selling is a valid economic receipt, but cannot prove the player mined it.
  if(sale.channel==='guild')return {skipped:true,reason:'sale-is-not-harvest'};
  const seasons=await db.query("SELECT season_id,starts_at,ends_at FROM jarvis_progression_seasons WHERE state='active' AND starts_at<=? AND ends_at>?",[clock(),clock()]);
  if(seasons.length!==1||seasons[0].season_id!=='S01')throw Error('Spice quest season is unavailable.');
  const season=seasons[0];
  // Historical sales outside this season must not clog reconnect recovery.
  if(sale.posted_at<Number(season.starts_at)||sale.posted_at>=Number(season.ends_at))return {skipped:true};
  const evidence={eventId:sale.id,accountId:user.id,minecraftUuid:uuid,seasonId:season.season_id,quantity:Number(sale.quantity),occurredAt:sale.posted_at,reference:'spice-sale:'+sale.channel+':'+sale.id};
  if(!contraband)throw Error('Reputation smuggling evidence is unavailable.');
  await contraband.record(user,{...evidence,metric:'pol-repeat-smuggling'});
  return {recorded:true};
 };
}
