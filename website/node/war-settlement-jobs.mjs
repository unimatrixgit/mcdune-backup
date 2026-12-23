import {randomUUID} from 'node:crypto';
export const WAR_SETTLEMENT_JOB_SCHEMA=`CREATE TABLE IF NOT EXISTS jarvis_war_settlement_jobs(campaign_id CHAR(36) PRIMARY KEY,state VARCHAR(16) NOT NULL,attempts INTEGER NOT NULL,retry_at BIGINT NOT NULL,lease_id CHAR(36) NULL,lease_until BIGINT NOT NULL,last_error VARCHAR(160) NULL,receipt_json TEXT NULL,created_at BIGINT NOT NULL,updated_at BIGINT NOT NULL) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4`;
export async function queueWarSettlement(tx,campaignId,now=Date.now()){
 await tx.query("INSERT INTO jarvis_war_settlement_jobs VALUES(?,'pending',0,0,NULL,0,NULL,NULL,?,?) ON DUPLICATE KEY UPDATE campaign_id=VALUES(campaign_id)",[campaignId,now,now]);
}
export async function drainWarSettlements(store,settle,{clock=Date.now,limit=5}={}){
 if(!Number.isSafeInteger(limit)||limit<1||limit>20)throw TypeError('Invalid settlement batch size.');
 const jobs=await store.query("SELECT campaign_id FROM jarvis_war_settlement_jobs WHERE state='pending' AND retry_at<=? AND lease_until<=? ORDER BY created_at,campaign_id LIMIT "+limit,[clock(),clock()]);
 for(const job of jobs){
  const token=randomUUID(),claimed=await store.query("UPDATE jarvis_war_settlement_jobs SET lease_id=?,lease_until=?,attempts=attempts+1,updated_at=? WHERE campaign_id=? AND state='pending' AND lease_until<=? AND retry_at<=?",[token,clock()+120000,clock(),job.campaign_id,clock(),clock()]);if(!claimed.affectedRows)continue;
  try{const receipt=await settle(job.campaign_id);if(receipt?.state!=='applied')throw Error('Settlement remains pending');await store.query("UPDATE jarvis_war_settlement_jobs SET state='applied',lease_id=NULL,lease_until=0,last_error=NULL,receipt_json=?,updated_at=? WHERE campaign_id=? AND lease_id=?",[JSON.stringify(receipt),clock(),job.campaign_id,token]);}
  catch{await store.query("UPDATE jarvis_war_settlement_jobs SET retry_at=?,lease_id=NULL,lease_until=0,last_error='Current conquest deeds require verification',updated_at=? WHERE campaign_id=? AND lease_id=?",[clock()+30000,clock(),job.campaign_id,token]);}
 }
}
