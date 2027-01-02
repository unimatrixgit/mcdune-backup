import {createEconomicSnapshots} from './jarvis-economic-snapshots.mjs';
import {readFederalReserve} from './federal-reserve.mjs';
const periods={'7D':7,'30D':30,'90D':90,'1Y':366};
export function createEconomyHistory(db,{clock=Date.now,bank=null}={}){
 const reply=(body,status=200)=>Response.json(body,{status,headers:{'Cache-Control':status===200?'public, max-age=30':'no-store','X-Content-Type-Options':'nosniff'}});
 return async request=>{
  if(request.method!=='GET')return reply({message:'Read-only economic records.'},405);
  const url=new URL(request.url),period=url.searchParams.get('period')||'30D';
  if([...url.searchParams.keys()].some(k=>k!=='period')||url.searchParams.getAll('period').length>1||!Object.hasOwn(periods,period))return reply({message:'Choose a valid observation period.'},400);
  try{
   const now=clock(),fed=bank?await readFederalReserve(bank):null;
   if(fed?.enabled&&fed.state==='awaiting-payroll')return reply({state:'awaiting-payroll',period,baselineId:fed.epoch,records:[],asOf:now,resetAt:fed.resetAt,message:'Federal Reserve enabled. The first completed payroll after the reset establishes the reference. No payroll is started automatically by this service.'});
   const latest=fed?.enabled?{baseline_id:fed.baselineId}:(await db.query('SELECT baseline_id FROM jarvis_economic_snapshots WHERE observed_at<=? ORDER BY observed_at DESC,id DESC LIMIT 1',[now]))[0];
   if(!latest)return reply({state:'awaiting-baseline',period,records:[],asOf:now});
   const reader=createEconomicSnapshots(db,null,{authorize:async()=>false,clock});
   const records=await reader.history({baselineId:latest.baseline_id,since:Math.max(0,now-periods[period]*86400000),until:now,limit:1464});
   return reply({state:'recorded',period,baselineId:latest.baseline_id,records,asOf:now});
  }catch{return reply({message:'Economic observations are temporarily unavailable.'},503);}
 };
}
