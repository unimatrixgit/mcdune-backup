import {randomUUID} from 'node:crypto';
import {validateCodeEdition} from '../control-panel/public/codex-code-format.mjs';
export const CODEX_CONSUMABLE_SCHEMA=`CREATE TABLE IF NOT EXISTS codex_consumable_instances(id CHAR(36) PRIMARY KEY,definition_id VARCHAR(64) NOT NULL,account_id CHAR(36) NOT NULL,issuer_id CHAR(36) NOT NULL,environment_id VARCHAR(48) NOT NULL,issue_request_id CHAR(36) NOT NULL UNIQUE,release_stage VARCHAR(8) NOT NULL,release_version VARCHAR(16) NOT NULL,season_id VARCHAR(8) NOT NULL,created_at BIGINT NOT NULL,revision INT NOT NULL,state VARCHAR(16) NOT NULL,use_request_id CHAR(36) NULL,used_at BIGINT NULL) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4`;
const uuid=v=>typeof v==='string'&&/^[a-f0-9]{8}-(?:[a-f0-9]{4}-){3}[a-f0-9]{12}$/i.test(v);
export async function initializeCodexConsumables(db){await db.query(CODEX_CONSUMABLE_SCHEMA);}
// Internal foundation: no public issuance endpoint. Every definition supplies domain checks.
export function createCodexConsumables(db,{proofs,definitions,edition,clock=Date.now}){
 const types=new Map(Object.entries(definitions));
 for(const [id,d] of types)if(!/^[a-z][a-z0-9-]{0,63}$/.test(id)||!['authorizeIssue','authorizeUse','apply'].every(k=>typeof d[k]==='function'))throw TypeError('Incomplete J.A.R.V.I.S. definition');
 const definition=id=>{const d=types.get(id);if(!d)throw Error('Unknown J.A.R.V.I.S. definition');return d;};
 const output=row=>({id:row.id,definitionId:row.definition_id,state:row.state,edition:{stage:row.release_stage,version:row.release_version,season:row.season_id},proof:row.state==='available'?proofs.issue({instanceId:row.id,revision:Number(row.revision)}):null});
 return Object.freeze({
  async issue(actor,{definitionId,accountId,requestId}){
   if(!uuid(actor?.id)||!uuid(accountId)||!uuid(requestId))throw TypeError('Invalid J.A.R.V.I.S. issuance');
   const d=definition(definitionId),origin=validateCodeEdition(await edition());
   return db.transaction(async tx=>{
    await d.authorizeIssue(tx,actor,{accountId});
    const prior=await tx.first('SELECT * FROM codex_consumable_instances WHERE issue_request_id=? FOR UPDATE',[requestId]);
    if(prior){if(prior.account_id!==accountId||prior.definition_id!==definitionId||prior.environment_id!==proofs.environment||prior.issuer_id!==actor.id)throw Error('J.A.R.V.I.S. request conflict');return output(prior);}
    const row={id:randomUUID(),definition_id:definitionId,account_id:accountId,release_stage:origin.stage,release_version:origin.version,season_id:origin.season,revision:1,state:'available'};
    await tx.query('INSERT INTO codex_consumable_instances(id,definition_id,account_id,issuer_id,environment_id,issue_request_id,release_stage,release_version,season_id,created_at,revision,state) VALUES(?,?,?,?,?,?,?,?,?,?,?,?)',[row.id,definitionId,accountId,actor.id,proofs.environment,requestId,origin.stage,origin.version,origin.season,clock(),1,'available']);
    return output(row);
   });
  },
  async use(actor,{proof,requestId}){
   if(!uuid(requestId))throw TypeError('Invalid J.A.R.V.I.S. action');const identity=proofs.verify(proof);
   return db.transaction(async tx=>{
    const row=await tx.first('SELECT * FROM codex_consumable_instances WHERE id=? FOR UPDATE',[identity.instanceId]);
    if(!row||row.environment_id!==identity.environment)throw Error('J.A.R.V.I.S. instance unavailable');
    const d=definition(row.definition_id);await d.authorizeUse(tx,actor,{accountId:row.account_id,instanceId:row.id});
    if(row.state==='used'&&row.use_request_id===requestId)return {id:row.id,replayed:true};
    if(row.state!=='available'||Number(row.revision)!==identity.revision)throw Error('J.A.R.V.I.S. instance already used or changed');
    // Handler writes must use tx; external delivery belongs in its durable outbox.
    await d.apply(tx,actor,{instanceId:row.id,accountId:row.account_id,requestId});
    await tx.query("UPDATE codex_consumable_instances SET state='used',revision=revision+1,use_request_id=?,used_at=? WHERE id=?",[requestId,clock(),row.id]);
    return {id:row.id,replayed:false};
   });
  }
 });
}
