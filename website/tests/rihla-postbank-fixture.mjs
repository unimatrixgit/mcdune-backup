import {randomUUID} from 'node:crypto';
import {PostbankService} from '../node/postbank-service.mjs';
import {BANK_VERSION} from '../node/postbank-catalogue.mjs';
import {entityId} from '../node/postbank-authority.mjs';
import {createRihlaPostbank} from '../node/rihla-postbank.mjs';

export async function rihlaPostbankFixture(bank,actors,{clock=()=>100}={}){
 const sourceIds=new Map();
 const authority=async actor=>({entities:[{
  id:entityId('person',actor.id),kind:'person',key:actor.id,name:actor.username??'Fixture',
  canView:true,canActivate:true,canPay:true
 }]});
 const service=new PostbankService(bank,authority);
 for(const actor of actors){
  const id=entityId('person',actor.id);
  await service.activate(actor,{entityId:id,packageKey:'pb_flow',termsVersion:BANK_VERSION,accepted:true,requestId:randomUUID()});
  const row=await bank.first(`SELECT a.id FROM pb_accounts a JOIN pb_clients c ON c.client_number=a.client_number
   WHERE c.entity_id=? AND a.type_code='102'`,[id]);
  sourceIds.set(actor.id,row.id);
 }
 const postbank=createRihlaPostbank(bank,{authority,backingSystemKey:'sys_rihla_test',clock});
 const addAccount=key=>bank.query("INSERT INTO pb_accounts(system_key,type_code,display_name,balance_minor,created_at) VALUES(?,'999','Fixture',0,0)",[key]);
 const fund=(actor,amount)=>bank.query('UPDATE pb_accounts SET balance_minor=? WHERE id=?',[amount,sourceIds.get(actor.id)]);
 const account=actor=>bank.first('SELECT balance_minor,reserved_minor FROM pb_accounts WHERE id=?',[sourceIds.get(actor.id)]);
 return {postbank,addAccount,fund,account};
}
