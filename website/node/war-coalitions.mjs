import {warPartyKey} from '../control-panel/public/war-exchange-policy.mjs';
import {randomUUID} from 'node:crypto';
export const WAR_COALITION_SCHEMA=`CREATE TABLE IF NOT EXISTS jarvis_war_coalitions(proposal_id CHAR(36) NOT NULL,side_key VARCHAR(50) NOT NULL,ally_kind VARCHAR(12) NOT NULL,ally_id VARCHAR(36) NOT NULL,side_actor_id CHAR(36) NULL,ally_actor_id CHAR(36) NULL,updated_at BIGINT NOT NULL,PRIMARY KEY(proposal_id,ally_kind,ally_id)) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4`;
const fail=message=>{throw Object.assign(Error(message),{status:409});};
export async function readWarCoalitions(store,id,{authorize=null,requireAgreement=false}={}){
 const rows=await store.query('SELECT * FROM jarvis_war_coalitions WHERE proposal_id=? ORDER BY side_key,ally_kind,ally_id',[id]),result=[];
 for(const row of rows){const [kind,...rest]=row.side_key.split(':'),side={kind,id:rest.join(':')},ally={kind:row.ally_kind,id:row.ally_id};let accepted=!!row.side_actor_id&&!!row.ally_actor_id;
  if(accepted&&authorize)accepted=!!await authorize({id:row.side_actor_id},side.kind,side.id)&&!!await authorize({id:row.ally_actor_id},ally.kind,ally.id);
  if(requireAgreement&&!accepted)fail('Every coalition invitation needs current approval from both organisations.');result.push({sideKey:row.side_key,ally,accepted});
 }return result;
}
export async function changeWarCoalition(tx,{proposal,input,actor,authorize,choices,now}){
 const intent={requestId:input.requestId,party:input.party,side:input.side,ally:input.ally,accept:input.accept};
 const history=await tx.query("SELECT actor_id,details FROM jarvis_war_history WHERE proposal_id=? AND action='coalition-consent'",[proposal.id]);
 const previous=history.find(h=>JSON.parse(h.details).intent.requestId===input.requestId);
 if(previous){const saved=JSON.parse(previous.details);if(previous.actor_id!==actor.id||JSON.stringify(saved.intent)!==JSON.stringify(intent))fail('Coalition reference conflict.');return {...saved.result,replayed:true};}
 if(proposal.state!=='open'||proposal.mode==='clan'||Number(proposal.revision)!==input.revision)fail('Coalition terms are editable only on a current open political proposal.');
 const parties=JSON.parse(proposal.parties_json),side=parties.find(p=>warPartyKey(p)===warPartyKey(input.side||{})),ally=choices.find(p=>warPartyKey(p)===warPartyKey(input.ally||{}));
 if(!side||!ally||parties.some(p=>warPartyKey(p)===warPartyKey(ally))||!['politics','clan'].includes(ally.kind))fail('Choose an independent clan or political office and a declared side.');
 if(ally.id==='emperor'&&proposal.mode!=='world')fail('The Emperor already has a fixed side in this scenario.');
 const acting=warPartyKey(input.party),sideKey=warPartyKey(side),allyKey=warPartyKey(ally);if(![sideKey,allyKey].includes(acting)||!await authorize(actor,input.party.kind,input.party.id))fail('Only the side and invited organisation may change this agreement.');
 const old=await tx.first('SELECT * FROM jarvis_war_coalitions WHERE proposal_id=? AND ally_kind=? AND ally_id=? FOR UPDATE',[proposal.id,ally.kind,ally.id]);
 if(!old&&(await tx.query('SELECT ally_id FROM jarvis_war_coalitions WHERE proposal_id=?',[proposal.id])).length>=32)fail('This coalition register is full.');
 if(old&&old.side_key!==sideKey)fail('This organisation already has a proposal on another side. Leave it before switching sides.');
 if(typeof input.accept!=='boolean')fail('Confirm or withdraw your coalition consent.');
 if(!input.accept){if(old)await tx.query('DELETE FROM jarvis_war_coalitions WHERE proposal_id=? AND ally_kind=? AND ally_id=?',[proposal.id,ally.kind,ally.id]);}
 else{const sideActor=acting===sideKey?actor.id:old?.side_actor_id||null,allyActor=acting===allyKey?actor.id:old?.ally_actor_id||null;await tx.query('INSERT INTO jarvis_war_coalitions VALUES(?,?,?,?,?,?,?) ON DUPLICATE KEY UPDATE side_actor_id=VALUES(side_actor_id),ally_actor_id=VALUES(ally_actor_id),updated_at=VALUES(updated_at)',[proposal.id,sideKey,ally.kind,ally.id,sideActor,allyActor,now]);}
 await tx.query('DELETE FROM jarvis_war_slots WHERE proposal_id=?',[proposal.id]);await tx.query('DELETE FROM jarvis_war_rosters WHERE proposal_id=?',[proposal.id]);await tx.query('UPDATE jarvis_war_proposals SET revision=revision+1,updated_at=? WHERE id=?',[now,proposal.id]);
 const result={sideKey,ally:{kind:ally.kind,id:ally.id},accepted:!!input.accept&&!!(acting===sideKey||old?.side_actor_id)&&!!(acting===allyKey||old?.ally_actor_id)};
 await tx.query('INSERT INTO jarvis_war_history VALUES(?,?,?,?,?,?)',[randomUUID(),proposal.id,actor.id,'coalition-consent',JSON.stringify({intent,result}),now]);
 return result;
}
