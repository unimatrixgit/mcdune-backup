import {exchangeListing} from './game-exchange-service.mjs';
import {minecraftItemOrigin} from './minecraft-item-payload.mjs';
import {createBankTradePolicy} from './world-trade-governance.mjs';
const schema=value=>/^[a-z][a-z0-9_]{2,63}$/.test(value||'');
const fail=()=>{throw Object.assign(Error('Verified Exchange reporting is temporarily unavailable. No decision was charged.'),{status:503});};
export function aggregateMarketReport(rows,policy,now){
 if(rows.length>5000)fail();const worlds=new Map();let listedStacks=0,units=0n,askingValue=0n,unsupported=0;
 for(const row of rows){let offer;try{offer=exchangeListing(row);}catch{unsupported++;continue;}const world=minecraftItemOrigin(row.payload,row.material)||'unregistered';if(policy[world]?.embargoUntil>now)continue;
  const group=worlds.get(world)||{world,listedStacks:0,units:0n,askingValue:0n};group.listedStacks++;group.units+=BigInt(offer.quantity);group.askingValue+=BigInt(offer.quantity)*BigInt(offer.priceMinor);worlds.set(world,group);listedStacks++;units+=BigInt(offer.quantity);askingValue+=BigInt(offer.quantity)*BigInt(offer.priceMinor);
 }
 return{schema:'pol-market-report-v1',observedAt:now,scope:'Currently available Exchange item listings; suspended goods excluded. Asking value is listed stock value, not completed sales.',listedStacks,units:String(units),askingValueMinor:String(askingValue),unsupportedListings:unsupported,byWorld:[...worlds.values()].sort((a,b)=>a.world.localeCompare(b.world)).map(g=>({world:g.world,listedStacks:g.listedStacks,units:String(g.units),askingValueMinor:String(g.askingValue)}))};
}
export function createPoliticalMarketReports(db,bank,settings={}){
 let gameSchema;try{const url=new URL(settings.DUNE_INVENTORY_DATABASE_URL||'');if(url.protocol==='mysql:')gameSchema=url.pathname.slice(1);}catch{}
 let readyPromise;const tradePolicy=db.worldTradeEnabled?createBankTradePolicy(db,bank):async()=>({});
 async function ready(){if(!readyPromise)readyPromise=(async()=>{
  if(!bank||!schema(gameSchema))fail();
  const sql='SELECT DATABASE() db,@@hostname host,@@port port,@@server_id server_id';
  const [central,b]=await Promise.all([db.query(sql).then(r=>r[0]),bank.first(sql)]);if(!b||!central||!schema(b.db)||['host','port','server_id'].some(k=>String(central[k])!==String(b[k])))fail();
  const inventory=await bank.query("SELECT TABLE_NAME name,ENGINE engine FROM information_schema.TABLES WHERE TABLE_SCHEMA=? AND TABLE_NAME='dune_exchange_listings'",[gameSchema]);
  if(!inventory.some(r=>r.name==='dune_exchange_listings'&&r.engine==='InnoDB'))fail();
  return{game:gameSchema,bank:b.db};
 })().catch(e=>{readyPromise=null;throw e;});return readyPromise;}
 async function report(tx,d,now){const names=await ready(),rows=await tx.query('SELECT id,material,payload,quantity,price FROM `'+names.game+'`.`dune_exchange_listings` ORDER BY id LIMIT 5001'),result=aggregateMarketReport(rows,await tradePolicy(tx,now),now);
  if(d.office==='spacing_guild'){
   const tables=await tx.query("SELECT TABLE_NAME name,ENGINE engine FROM information_schema.TABLES WHERE TABLE_SCHEMA=? AND TABLE_NAME IN ('pb_guild_passages','pb_smuggler_passages')",[names.bank]);if(!['pb_guild_passages','pb_smuggler_passages'].every(name=>tables.some(r=>r.name===name&&r.engine==='InnoDB')))fail();
   const journeys=await tx.query("SELECT p.destination,COUNT(*) total FROM `"+names.bank+"`.`pb_guild_passages` p WHERE p.state='arrived' AND NOT EXISTS(SELECT 1 FROM `"+names.bank+"`.`pb_smuggler_passages` s WHERE s.id=p.id) AND p.arrived_at>=? AND p.arrived_at<=? GROUP BY p.destination ORDER BY p.destination",[now-7*86400000,now]);
   result.transport={startsAt:now-7*86400000,endsAt:now,scope:'Confirmed Guild arrivals in the preceding seven days; no passenger or payment details.',arrivals:journeys.map(j=>{if(!['lobby','arrakis','caladan','giedi_prime','kaitain','sigma_draconis_iv'].includes(j.destination)||!Number.isSafeInteger(Number(j.total))||Number(j.total)<0)fail();return{world:j.destination,total:Number(j.total)};})};
  }return result;
 }
 return{ready,report};
}
