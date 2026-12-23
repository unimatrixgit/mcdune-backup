import {createGazettePublisher} from './jarvis-gazette.mjs';
export function createProgressionMilestoneNews(db,keys,{clock=Date.now}={}){
 const publisherIdentity=Object.freeze({source:'progression-milestones'});
 const publisher=createGazettePublisher(db,keys,{clock,authorize:async actor=>actor===publisherIdentity,resolve:async(event,tx)=>{
  const row=await tx.first("SELECT o.account_id,o.season_id,o.purpose,o.created_at,a.username,a.display_name,p.level_no,s.level_cap FROM jarvis_progression_outbox o JOIN site_accounts a ON a.id=o.account_id JOIN jarvis_progression_accounts p ON p.account_id=o.account_id JOIN jarvis_progression_seasons s ON s.season_id=o.season_id WHERE o.id=? FOR UPDATE",[event.sourceId]);
  if(!row)return null;const level=Number(row.purpose.slice(6));if(!['level-'+Math.max(1,Math.floor(Number(row.level_cap)/2)),'level-'+row.level_cap].includes(row.purpose)||Number(row.level_no)<level)return null;
  const name=String(row.display_name||row.username).slice(0,60),complete=level===Number(row.level_cap);
  return {title:name+' reached level '+level,body:name+' has reached '+(complete?'the seasonal level cap':'the halfway level milestone')+' in '+row.season_id+'.\n\nRecorded by J.A.R.V.I.S. Gazette.',category:'community',occurredAt:Number(row.created_at)};
 }});
 return Object.freeze({async drain(){
  const jobs=await db.query("SELECT id FROM jarvis_progression_outbox WHERE state='queued' AND purpose LIKE 'level-%' ORDER BY created_at,id LIMIT 20");let published=0,failed=0;
  for(const job of jobs)try{
   await publisher.publish(publisherIdentity,{type:'progression-milestone',sourceId:job.id,visibility:'public',confirmed:true});
   await db.query("UPDATE jarvis_progression_outbox SET state='published' WHERE id=? AND state='queued'",[job.id]);published++;
  }catch{failed++;}
  return {published,failed};
 }});
}
