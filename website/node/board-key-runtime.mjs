import {spawn} from 'node:child_process';
import {existsSync} from 'node:fs';
import {initializeBoardStates,createBoardStateKeys} from './board-state-keys.mjs';
import {initializeBoardDelegations,createBoardDelegations} from './board-control-delegation.mjs';
import {createBoardDeedResolver,boardReadStore} from './board-deed-source.mjs';
import {boardSourceObservations} from './board-source-watch.mjs';
import {can} from './permissions.mjs';
const nativePath='/home/dunerealms/apps/integrations/mybb/publish-board-keys.php';
const fingerprint=value=>typeof value==='string'&&/^[a-f0-9]{64}$/.test(value);
export function nativeBoardPublisher({path=nativePath,timeoutMs=45000}={}){
 async function execute(input){
  if(!existsSync(path))throw Error('Native board publisher unavailable');
  return new Promise((resolve,reject)=>{
   const child=spawn('/usr/bin/php',[path],{stdio:['pipe','pipe','pipe']});let output='',bytes=0,settled=false;
   const finish=(error,result)=>{if(settled)return;settled=true;clearTimeout(timer);error?reject(error):resolve(result);};
   const timer=setTimeout(()=>{child.kill();finish(Error('Native board publisher timed out'));},timeoutMs);timer.unref?.();
   child.stdout.setEncoding('utf8');child.stdout.on('data',part=>{bytes+=Buffer.byteLength(part);if(bytes>131072){child.kill();finish(Error('Native board response exceeds its bound'));}else output+=part;});
   child.stderr.resume();child.stdin.on('error',()=>{});child.once('error',()=>finish(Error('Native board publisher unavailable')));
   child.once('close',code=>{if(code!==0)return finish(Error('Native board publication failed'));try{finish(null,JSON.parse(output));}catch{finish(Error('Native board response unavailable'));}});
   child.stdin.end(JSON.stringify(input));
  });
 }
 return Object.freeze({capabilities:()=>execute({mode:'capabilities'}),inspect:()=>execute({mode:'inspect'}),publish:records=>execute({mode:'apply',records})});
}
export async function prepareBoardKeyReadModel(db,{native=nativeBoardPublisher()}={}){
 let capability;try{capability=await native.capabilities();}catch{return false;}
 if(capability?.protocol!==1||capability.template!=='private-organisation'||capability.templateVersion!==1||!['clan','company','politics'].every(k=>capability.kinds?.includes(k)))return false;
 await initializeBoardStates(db);await initializeBoardDelegations(db);db.boardStateKeysEnabled=true;return true;
}
export async function openBoardKeyRuntime(db,keys,settings,{native=nativeBoardPublisher(),clock=Date.now,logger=console,authorizeStaff=null}={}){
 if(settings.SYSTEM_BOARDS_ENABLED!=='1'||!keys||!await prepareBoardKeyReadModel(db,{native}))return null;
 const publisher=Object.freeze({service:'board-key-publication'}),baseSource=createBoardDeedResolver(db,{clock});
 authorizeStaff||=async(actor,store)=>{const reader=boardReadStore(store,db),fresh=await reader.first("SELECT id,username,role FROM site_accounts WHERE id=? AND password_hash NOT LIKE '!%'",[actor.id]);return !!fresh&&await can(reader,fresh,'web.forum.admin');};
 const delegations=createBoardDelegations(db,keys,{resolveSource:baseSource,authorizeStaff,clock});
 const resolveSource=async(store,kind,id)=>delegations.effective(kind,id,await baseSource(store,kind,id),store);
 const boards=createBoardStateKeys(db,keys,{resolveSource,authorizePublisher:async actor=>actor===publisher,clock});
 const failedSources=new Map();let running=false;
 return Object.freeze({boards,delegations,async drain(){
  if(running)return {busy:true};running=true;let jobs=[];
  try{
   const changes=await boardSourceObservations(db,{clock});let refreshed=0,sourceFailures=0;
   for(const change of changes){const identity=change.kind+':'+change.id,previous=failedSources.get(identity);if(previous?.fingerprint===change.watchFingerprint&&previous.retryAt>clock())continue;if(refreshed+sourceFailures>=25)break;
    try{await boards.refresh(change.kind,change.id,change);failedSources.delete(identity);refreshed++;}catch{failedSources.set(identity,{fingerprint:change.watchFingerprint,retryAt:clock()+300000});sourceFailures++;}
   }
   const inspection=await native.inspect();if(inspection?.protocol!==1||!fingerprint(inspection.groupsRevision))throw Error('Native board policy inspection unavailable');
   await boards.queueNativePolicy(publisher,inspection.groupsRevision);jobs=await boards.claimBatch(publisher);if(!jobs.length)return {refreshed,sourceFailures,published:0,failed:sourceFailures};
   const refs=jobs.map(({keyId,revision,fingerprint,leaseToken})=>({keyId,revision,fingerprint,leaseToken})),result=await native.publish(refs);
   if(result?.protocol!==1||!fingerprint(result.groupsRevision)||!Array.isArray(result.records)||result.records.length!==jobs.length||new Set(result.records.map(r=>r.keyId)).size!==jobs.length||result.records.some(r=>!jobs.some(j=>j.keyId===r.keyId)||!['applied','review','superseded','stale'].includes(r.state)))throw Error('Native board receipts are incomplete');
   let published=0,failed=sourceFailures;
   for(const job of jobs){const receipt=result.records.find(r=>r.keyId===job.keyId);
    try{if(receipt.state==='applied'){
      if(receipt.revision!==job.revision||receipt.fingerprint!==job.fingerprint)throw Error('Native board receipt scope changed');
      if((await boards.acknowledge(publisher,{...job,native:receipt.native,policyFingerprint:result.groupsRevision})).accepted)published++;
     }else if(['review','superseded'].includes(receipt.state)){await boards.review(publisher,job);failed++;}else{await boards.retry(publisher,job);failed++;}
    }catch{await boards.retry(publisher,job);failed++;}
   }
   return {refreshed,sourceFailures,published,failed};
  }catch{
   for(const job of jobs)await boards.retry(publisher,job).catch(()=>{});
   logger.warn?.('Board key publication remains queued; native content was preserved');return {failed:1,published:0};
  }finally{running=false;}
 }});
}
