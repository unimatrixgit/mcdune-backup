import {randomUUID} from 'node:crypto';

// Domain handlers run AFTER the lease transaction. Existing quest/key/war
// services may open their own transactions; none is nested beneath this lease.
// Every handler must bind its side effect to the original durable order ID.
export async function processImperialRaidJobs(db,handlers,{clock=Date.now,limit=20,leaseMs=30000,makeId=randomUUID}={}){
 if(!Number.isSafeInteger(limit)||limit<1||limit>100||!Number.isSafeInteger(leaseMs)||leaseMs<1000||leaseMs>300000)throw TypeError('Bounded raid recovery worker required');
 const now=clock(),rows=await db.query("SELECT order_id,kind FROM jarvis_imperial_raid_jobs WHERE state='queued' OR (state='processing' AND lease_until<=?) ORDER BY COALESCE(attempted_at,created_at),created_at,order_id,kind LIMIT "+limit,[now]);
 const result={attempted:0,completed:0,deferred:0};
 for(const ref of rows){
  const token=makeId(),job=await db.transaction(async tx=>{
   const row=await tx.first('SELECT * FROM jarvis_imperial_raid_jobs WHERE order_id=? AND kind=? FOR UPDATE',[ref.order_id,ref.kind]);
   if(!row||row.state!=='queued'&&!(row.state==='processing'&&Number(row.lease_until)<=clock()))return null;
   await tx.query("UPDATE jarvis_imperial_raid_jobs SET state='processing',attempted_at=?,lease_token=?,lease_until=? WHERE order_id=? AND kind=?",[clock(),token,clock()+leaseMs,row.order_id,row.kind]);return row;
  });
  if(!job)continue;result.attempted++;
  try{
   const handler=handlers[job.kind];if(typeof handler!=='function')throw Error('Raid recovery adapter unavailable');
   const response=await handler(job,JSON.parse(job.payload_json));
   if(!response||response.done===false)throw Error('Raid recovery remains pending');
   const saved=await db.query("UPDATE jarvis_imperial_raid_jobs SET state='completed',completed_at=?,lease_token=NULL,lease_until=NULL,result_json=? WHERE order_id=? AND kind=? AND state='processing' AND lease_token=?",[clock(),JSON.stringify(response),job.order_id,job.kind,token]);
   if(Number(saved.affectedRows||0)===1)result.completed++;else result.deferred++;
  }catch{
   // No raw bank response, item payload, player ID or secret is logged here.
   await db.query("UPDATE jarvis_imperial_raid_jobs SET state='queued',lease_token=NULL,lease_until=NULL WHERE order_id=? AND kind=? AND state='processing' AND lease_token=?",[job.order_id,job.kind,token]);result.deferred++;
  }
 }
 return result;
}
