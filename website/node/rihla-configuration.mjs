import {randomUUID} from 'node:crypto';
import {REGISTRY_ACTOR} from './postbank-registry.mjs';

export const RIHLA_BACKING_KEY='sys_rihla_cash';
export const RIHLA_CONFIGURATION=Object.freeze({RIHLA_POSTBANK_ENABLED:'true',RIHLA_CASH_ENABLED:'true',RIHLA_POSTBANK_BACKING_SYSTEM_KEY:RIHLA_BACKING_KEY});
export function rihlaEnvironment(payload){
 const lines=payload.split(/\r?\n/),seen=new Set();
 const output=lines.map(line=>{
  const match=line.match(/^\s*(?:export\s+)?([A-Z_]+)\s*=/);
  if(!match||!Object.hasOwn(RIHLA_CONFIGURATION,match[1]))return line;
  if(seen.has(match[1]))throw Error('Duplicate Rihla setting requires review');
  seen.add(match[1]);return match[1]+'='+RIHLA_CONFIGURATION[match[1]];
 });
 while(output.at(-1)==='')output.pop();
 for(const [key,value] of Object.entries(RIHLA_CONFIGURATION))if(!seen.has(key))output.push(key+'='+value);
 return output.join('\n')+'\n';
}
export function validateRihlaBacking(row){
 if(!row||row.system_key!==RIHLA_BACKING_KEY||row.type_code!=='999'||row.state!=='active'||row.client_number!==null||row.package_id!==null||BigInt(row.balance_minor)<0n||BigInt(row.reserved_minor)<0n||BigInt(row.reserved_minor)>BigInt(row.balance_minor))throw Error('Existing Rihla backing requires reconciliation');
 return row;
}
export async function provisionRihlaBacking(bank,{apply=false,clock=Date.now}={}){
 const inspect=async tx=>{
  const tax=await tx.first("SELECT id,state FROM pb_accounts WHERE system_key='sys_tax_treasury'");
  if(tax?.state!=='active')throw Error('Active tax treasury required');
  const row=await tx.first('SELECT * FROM pb_accounts WHERE system_key=?'+(apply?' FOR UPDATE':''),[RIHLA_BACKING_KEY]);
  if(row){validateRihlaBacking(row);return {created:false,systemKey:RIHLA_BACKING_KEY,id:String(row.id)};}
  if(!apply)return {created:false,wouldCreate:true,systemKey:RIHLA_BACKING_KEY,openingBalanceMinor:'0'};
  const now=clock();
  const result=await tx.query("INSERT INTO pb_accounts(system_key,type_code,display_name,balance_minor,reserved_minor,state,created_at) VALUES(?,'999','Rihla cash custody',0,0,'active',?)",[RIHLA_BACKING_KEY,now]);
  const created=validateRihlaBacking(await tx.first('SELECT * FROM pb_accounts WHERE id=?',[result.insertId]));
  await tx.query('INSERT INTO pb_audit(id,actor_id,action,entity_id,details,created_at) VALUES(?,?,?,?,?,?)',[randomUUID(),REGISTRY_ACTOR,'rihla_custody_configured',null,JSON.stringify({accountId:String(created.id),systemKey:RIHLA_BACKING_KEY,openingBalanceMinor:'0'}),now]);
  return {created:true,systemKey:RIHLA_BACKING_KEY,id:String(created.id),openingBalanceMinor:'0'};
 };
 return apply?bank.transaction(inspect):inspect(bank);
}
