import {randomUUID} from 'node:crypto';
import {spawn} from 'node:child_process';
import {money} from './postbank-catalogue.mjs';
export function nativeCreditTicket(payload){return new Promise((resolve,reject)=>{
 const child=spawn('/usr/bin/php',['/home/dunerealms/apps/integrations/osticket/bank-credit-ticket.php'],{stdio:['pipe','pipe','ignore']});let output='',done=false;
 const fail=()=>{if(done)return;done=true;clearTimeout(timer);child.kill();reject(Error('Credit support synchronisation pending'));};
 const timer=setTimeout(fail,45000);child.on('error',fail);child.stdin.on('error',fail);child.stdout.on('data',v=>{output+=v;if(output.length>16384)fail();});
 child.on('close',code=>{if(done)return;try{const result=JSON.parse(output);if(code||result.ok!==true||!Number.isSafeInteger(result.ticketId)||result.ticketId<1||typeof result.ticketNumber!=='string'||result.ticketNumber.length>64)throw Error();done=true;clearTimeout(timer);resolve(result);}catch{fail();}});child.stdin.end(JSON.stringify(payload));
});}
export class PostbankCreditSupport{
 constructor(bank,central,{clock=Date.now,createTicket=nativeCreditTicket}={}){this.db=bank;this.central=central;this.clock=clock;this.createTicket=createTicket;}
 async process({loanId=null,limit=10}={}){
  const now=this.clock(),rows=await this.db.query("SELECT loan_id FROM pb_credit_support_jobs WHERE state<>'closed' AND next_attempt<=? AND lease_until<=?"+(loanId?' AND loan_id=?':'')+' ORDER BY next_attempt,loan_id LIMIT '+Math.min(25,Math.max(1,limit)),[now,now,...loanId?[loanId]:[]]);let linked=0,failed=0;
  for(const job of rows){
   const token=randomUUID(),claim=await this.db.query("UPDATE pb_credit_support_jobs SET lease_token=?,lease_until=? WHERE loan_id=? AND state<>'closed' AND lease_until<=?",[token,now+90000,job.loan_id,now]);if(!claim.affectedRows)continue;
   try{
    const loan=await this.db.first('SELECT l.*,e.display_name entity_name FROM pb_credit_loans l JOIN pb_entities e ON e.id=l.entity_id WHERE l.id=?',[job.loan_id]);
    if(!loan||loan.product_key.startsWith('grant_'))throw Error('Invalid manual application job');
    const user=await this.central.prepare('SELECT username FROM site_accounts WHERE id=?').bind(loan.created_by).first();
    const result=await this.createTicket({applicationId:loan.id,userId:loan.created_by,username:user?.username||'DuneRealms member',entity:loan.entity_name,product:loan.product_key,amount:money(loan.principal_minor),monthly:money(loan.monthly_minor),months:Number(loan.months),motivation:loan.motivation,state:loan.state});
    await this.db.query("UPDATE pb_credit_support_jobs SET state=?,ticket_id=?,ticket_number=?,attempts=0,next_attempt=?,lease_token='',lease_until=0,last_error='' WHERE loan_id=? AND lease_token=?",[loan.state==='submitted'?'linked':'closed',result.ticketId,result.ticketNumber,this.clock()+60000,loan.id,token]);linked++;
   }catch{
    await this.db.query("UPDATE pb_credit_support_jobs SET attempts=attempts+1,next_attempt=?,lease_token='',lease_until=0,last_error='Support synchronisation pending' WHERE loan_id=? AND lease_token=?",[this.clock()+60000,job.loan_id,token]);failed++;
   }
  }return {linked,failed};
 }
}
