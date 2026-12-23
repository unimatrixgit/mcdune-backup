import {randomUUID,createHash} from 'node:crypto';
const uuid=v=>typeof v==='string'&&/^[a-f0-9]{8}(?:-[a-f0-9]{4}){3}-[a-f0-9]{12}$/i.test(v);
const first=async(db,sql,args=[])=>{const rows=await db.query(sql,args);return rows[0]||null;};
const hash=value=>createHash('sha256').update(JSON.stringify(value)).digest('hex');
const stableId=value=>{const h=hash(value);return h.slice(0,8)+'-'+h.slice(8,12)+'-5'+h.slice(13,16)+'-8'+h.slice(17,20)+'-'+h.slice(20,32);};
const amount=value=>Number.isSafeInteger(value)&&value>0&&value<=1000000000000;
export const SERVER_PROJECT_SCHEMA=[
 `CREATE TABLE IF NOT EXISTS jarvis_server_projects(id CHAR(36) PRIMARY KEY,applicant_id CHAR(36) NOT NULL,title VARCHAR(100) NOT NULL,proposal TEXT NOT NULL,requested_minor BIGINT NOT NULL,approved_minor BIGINT NULL,reviewer_id CHAR(36) NULL,review_note TEXT NULL,state VARCHAR(24) NOT NULL,version INT NOT NULL,created_at BIGINT NOT NULL,updated_at BIGINT NOT NULL)`,
 `CREATE TABLE IF NOT EXISTS jarvis_project_commands(key_id CHAR(36) PRIMARY KEY,project_id CHAR(36) NOT NULL,request_id CHAR(36) NOT NULL UNIQUE,actor_id CHAR(36) NOT NULL,action VARCHAR(16) NOT NULL,fingerprint CHAR(64) NOT NULL,created_at BIGINT NOT NULL)`,
 `CREATE TABLE IF NOT EXISTS jarvis_project_jobs(id CHAR(36) PRIMARY KEY,project_id CHAR(36) NOT NULL,kind VARCHAR(16) NOT NULL,state VARCHAR(16) NOT NULL,created_at BIGINT NOT NULL)`,
 `CREATE TABLE IF NOT EXISTS jarvis_project_history(id CHAR(36) PRIMARY KEY,project_id CHAR(36) NOT NULL,key_id CHAR(36) NULL,actor_id CHAR(36) NOT NULL,action VARCHAR(32) NOT NULL,details_json TEXT NOT NULL,created_at BIGINT NOT NULL)`
];
export async function initializeServerProjects(db){for(const sql of SERVER_PROJECT_SCHEMA)await db.query(sql);}

// Requests, approvals and completion consume the ordinary J.A.R.V.I.S. key
// transaction. Cross-store effects are durable jobs with stable payment IDs.
export function createServerProjects(db,keys,{authorizePlayer,authorizeReview,banking,announce=async()=>{throw Error('Project news unavailable');},clock=Date.now}){
 if(typeof authorizePlayer!=='function'||typeof authorizeReview!=='function')throw TypeError('Project authority adapters required');
 async function user(actor,store=db){if(!uuid(actor?.id)||!await authorizePlayer(actor,store))throw Error('Current project identity required');}
 async function write(actor,input){
  const {action,projectId,requestId}=input||{};
  if(!['submit','approve','reject','complete'].includes(action)||!uuid(projectId)||!uuid(requestId))throw TypeError('Invalid project instruction');
  await user(actor);
  if(['approve','reject'].includes(action)&&!await authorizeReview(actor,db))throw Error('Current project review authority required');
  if(action==='submit'&&(projectId!==requestId||typeof input.title!=='string'||input.title.trim().length<3||input.title.length>100||typeof input.proposal!=='string'||input.proposal.trim().length<20||input.proposal.length>12000||!amount(input.requestedMinor)))throw TypeError('Review the project title, proposal and requested budget');
  const fingerprint=hash([actor.id,input]);
  const grant=await keys.issue({accountId:actor.id,keyType:'project-action',scopeId:'project:'+projectId+':'+requestId,authorize:async(tx,{keyId})=>{
   await user(actor,tx);const previous=await tx.first('SELECT fingerprint FROM jarvis_project_commands WHERE request_id=? FOR UPDATE',[requestId]);
   if(previous){if(previous.fingerprint!==fingerprint)throw Error('Project instruction reference conflict');return;}
   await tx.query('INSERT INTO jarvis_project_commands(key_id,project_id,request_id,actor_id,action,fingerprint,created_at) VALUES(?,?,?,?,?,?,?)',[keyId,projectId,requestId,actor.id,action,fingerprint,clock()]);
  }});
  const key=(await keys.list(actor.id)).find(k=>k.id===grant.id);
  if(key.status==='used')return {projectId,replayed:true};
  if(!key.code)throw Error('Project instrument unavailable');
  return keys.consume({accountId:actor.id,keyType:'project-action',code:key.code,targetId:projectId,requestId,apply:async(tx,{keyId})=>{
   await user(actor,tx);const command=await tx.first('SELECT fingerprint FROM jarvis_project_commands WHERE key_id=? FOR UPDATE',[keyId]);
   if(command?.fingerprint!==fingerprint)throw Error('Project instruction changed');
   const project=await tx.first('SELECT * FROM jarvis_server_projects WHERE id=? FOR UPDATE',[projectId]),now=clock();
   if(action==='submit'){
    if(project)throw Error('Project already exists');
    if(projectId!==requestId||typeof input.title!=='string'||input.title.trim().length<3||input.title.length>100||typeof input.proposal!=='string'||input.proposal.trim().length<20||input.proposal.length>12000||!amount(input.requestedMinor))throw TypeError('Review the project title, proposal and requested budget');
    await tx.query("INSERT INTO jarvis_server_projects(id,applicant_id,title,proposal,requested_minor,state,version,created_at,updated_at) VALUES(?,?,?,?,?,'submitted',1,?,?)",[projectId,actor.id,input.title.trim(),input.proposal.trim(),input.requestedMinor,now,now]);
   }else{
    if(!project||Number(project.version)!==input.version)throw Error('Project changed; reload its current version');
    if(['approve','reject'].includes(action)){
     if(project.state!=='submitted'||!await authorizeReview(actor,tx))throw Error('Current project review authority required');
     if(typeof input.note!=='string'||input.note.trim().length<3||input.note.length>2000)throw TypeError('A review note is required');
     if(action==='approve'&&(!amount(input.approvedMinor)||input.approvedMinor>Number(project.requested_minor)))throw TypeError('Approve a budget within the requested amount');
     await tx.query('UPDATE jarvis_server_projects SET state=?,approved_minor=?,reviewer_id=?,review_note=?,version=version+1,updated_at=? WHERE id=?',[action==='approve'?'funding-pending':'rejected',action==='approve'?input.approvedMinor:null,actor.id,input.note.trim(),now,projectId]);
     if(action==='approve')await tx.query("INSERT INTO jarvis_project_jobs(id,project_id,kind,state,created_at) VALUES(?,?,'fund','queued',?)",[requestId,projectId,now]);
    }else{
     if(project.state!=='active'||project.applicant_id!==actor.id&&!await authorizeReview(actor,tx))throw Error('Active project completion authority required');
     await tx.query("UPDATE jarvis_server_projects SET state='completion-pending',version=version+1,updated_at=? WHERE id=?",[now,projectId]);
     await tx.query("INSERT INTO jarvis_project_jobs(id,project_id,kind,state,created_at) VALUES(?,?,'close','queued',?)",[requestId,projectId,now]);
    }
   }
   await tx.query('INSERT INTO jarvis_project_history(id,project_id,key_id,actor_id,action,details_json,created_at) VALUES(?,?,?,?,?,?,?)',[randomUUID(),projectId,keyId,actor.id,action,JSON.stringify({requestId}),now]);
  }});
 }
 return Object.freeze({
  async list(actor){await user(actor);const reviewer=await authorizeReview(actor,db);const rows=await db.query('SELECT * FROM jarvis_server_projects'+(reviewer?'':' WHERE applicant_id=?')+' ORDER BY created_at DESC,id DESC LIMIT 100',reviewer?[]:[actor.id]);return {canReview:!!reviewer,projects:rows.map(p=>({id:p.id,own:p.applicant_id===actor.id,title:p.title,proposal:p.proposal,requestedMinor:Number(p.requested_minor),approvedMinor:p.approved_minor==null?null:Number(p.approved_minor),reviewNote:p.review_note,state:p.state,version:Number(p.version),canComplete:p.state==='active'&&(reviewer||p.applicant_id===actor.id),createdAt:Number(p.created_at)}))};},
  submit:(actor,input)=>write(actor,{action:'submit',projectId:input.requestId,requestId:input.requestId,title:input.title,proposal:input.proposal,requestedMinor:input.requestedMinor}),
  review:(actor,input)=>{if(typeof input.approve!=='boolean')throw TypeError('Invalid project review decision');return write(actor,{action:input.approve?'approve':'reject',projectId:input.projectId,requestId:input.requestId,version:input.version,note:input.note,approvedMinor:input.approve?input.approvedMinor:null});},
  complete:(actor,input)=>write(actor,{action:'complete',projectId:input.projectId,requestId:input.requestId,version:input.version}),
  async drain(){
   if(!banking)return {processed:0,failed:0,unavailable:true};
   for(const empty of await banking.exhausted?.()||[]){
    const source=await first(db,"SELECT id FROM jarvis_server_projects WHERE id=? AND state='active'",[empty.project_id]);if(!source)continue;
    await db.query("INSERT INTO jarvis_project_jobs(id,project_id,kind,state,created_at) VALUES(?,?,'close-empty','queued',?) ON DUPLICATE KEY UPDATE id=VALUES(id)",[stableId(['project-empty',source.id]),source.id,clock()]);
   }
   const jobs=await db.query("SELECT * FROM jarvis_project_jobs WHERE state='queued' ORDER BY created_at,id LIMIT 20");let processed=0,failed=0;
   for(const job of jobs)try{
    const project=await first(db,'SELECT * FROM jarvis_server_projects WHERE id=?',[job.project_id]);if(!project)throw Error('Project job source unavailable');
    if(job.kind==='fund'){
     await banking.fund({id:project.reviewer_id},{projectId:project.id,applicantId:project.applicant_id,requestId:job.id,title:project.title,amountMinor:Number(project.approved_minor)});
     await db.transaction(async tx=>{
      const current=await tx.first('SELECT state FROM jarvis_server_projects WHERE id=? FOR UPDATE',[project.id]);
      if(current.state==='funding-pending'){
       await tx.query("UPDATE jarvis_server_projects SET state='active',version=version+1,updated_at=? WHERE id=?",[clock(),project.id]);
       await tx.query("INSERT INTO jarvis_project_jobs(id,project_id,kind,state,created_at) VALUES(?,?,'announce','queued',?)",[randomUUID(),project.id,clock()]);
      }
      await tx.query("UPDATE jarvis_project_jobs SET state='completed' WHERE id=?",[job.id]);
     });
    }else if(job.kind==='announce'){
     if(!['active','completion-pending','completed'].includes(project.state))throw Error('Funded public project required');
     await announce(project);
     await db.query("UPDATE jarvis_project_jobs SET state='completed' WHERE id=?",[job.id]);
    }else if(['close','close-empty'].includes(job.kind)){
     const result=await banking.close({id:project.reviewer_id},{projectId:project.id,requestId:job.id,completed:job.kind==='close'});if(!result.closed)continue;
     await db.transaction(async tx=>{await tx.query("UPDATE jarvis_server_projects SET state='completed',version=version+1,updated_at=? WHERE id=? AND state IN ('active','completion-pending')",[clock(),project.id]);await tx.query("UPDATE jarvis_project_jobs SET state='completed' WHERE id=?",[job.id]);});
    }else throw Error('Unknown project job');
    processed++;
   }catch{failed++;}
   return {processed,failed};
  }
 });
}
