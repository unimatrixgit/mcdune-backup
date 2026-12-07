import {createImperialRaidCommerce} from './imperial-raid-commerce.mjs';
import {createImperialRaidOrders,lockImperialRaidGuard} from './imperial-raid-orders.mjs';
import {createImperialRaidWar} from './imperial-raid-war.mjs';
import {createImperialRaidQuests} from './imperial-raid-quests.mjs';
import {processImperialRaidJobs} from './imperial-raid-jobs.mjs';

export function createImperialRaidRuntime(db,bank,keys,{clock=Date.now,...adapters}={}){
 const commerce=createImperialRaidCommerce(db,bank,keys,{clock,...adapters});
 const orders=createImperialRaidOrders(db,{...commerce,clock}),war=createImperialRaidWar(db,bank,{clock,...adapters}),quests=createImperialRaidQuests(db,keys,{clock});
 return Object.freeze({
  async execute(input){await commerce.ready();return orders.execute(input);},
  async processJobs(){await commerce.ready();return processImperialRaidJobs(db,{war:war.launch,quest:(job,payload)=>quests.complete(job,payload),refund:async(_job,payload)=>db.transaction(async tx=>{
   await lockImperialRaidGuard(tx);const row=await tx.first('SELECT * FROM jarvis_imperial_raid_orders WHERE id=? FOR UPDATE',[payload.orderId]);
   if(!row||row.terminal_event_id!==payload.eventId||JSON.parse(row.outcome_json).outcome!==payload.outcome)throw Error('Original refund job binding required');
   if(row.war_campaign_id)return {done:true,refundState:'not_due',refundReason:'war_started'};
   const result=await commerce.refund(tx,row);return {...result,done:result.refundState==='posted'};
  })},{clock});}
 });
}
