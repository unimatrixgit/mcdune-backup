import test from 'node:test';
import assert from 'node:assert/strict';
import {prunePublishedArtifacts} from '../scripts/prune-ci-artifacts.mjs';
const sha='a'.repeat(40);
const artifact=(id,run_id,name='DuneRealms-Website',created_at='2026-11-16T00:00:00Z')=>({id,run_id,name,created_at});
function fixture({published=true,changing=false,current=true}={}){
 const deletes=[],reads=[];let liveReads=0;
 const request=async(url,options={})=>{
  reads.push(url);
  if(url.includes('/ci-build.json'))return Response.json({commit:published&&(!changing||++liveReads===1)?sha:'b'.repeat(40)});
  if(options.method==='DELETE'){deletes.push(url.split('/').pop());return new Response(null,{status:204});}
  if(url.endsWith('/actions/runs/10'))return Response.json({commit_sha:sha,prettyref:'main',status:'running'});
  if(url.includes('/actions/artifacts?'))return Response.json(url.endsWith('page=1')?[
   ...(current?[artifact(100,10,'DuneRealms-Website','2026-11-17T00:00:00Z')]:[]),
   artifact(99,9),artifact(98,8),artifact(97,7,'unrelated-backup'),artifact(101,11,'DuneRealms-Website','2026-11-18T00:00:00Z')]:[]);
  if(url.endsWith('/actions/runs/9'))return Response.json({status:'success'});
  if(url.endsWith('/actions/runs/8'))return Response.json({status:'running'});
  throw Error('Unexpected request '+url);
 };
 return {deletes,reads,request};
}
const run=f=>prunePublishedArtifacts({sha,runId:10,token:'fixture-token',request:f.request,attempts:1});
test('unconfirmed live build leaves all prior artifacts and avoids authenticated API calls',async()=>{
 const f=fixture({published:false});assert.equal((await run(f)).pruned,0);assert.deepEqual(f.deletes,[]);assert.equal(f.reads.length,1);
});
test('confirmed publication prunes only older completed website artifacts',async()=>{
 const f=fixture();assert.equal((await run(f)).pruned,1);assert.deepEqual(f.deletes,['99']);
});
test('missing current artifact fails closed',async()=>{
 const f=fixture({current:false});await assert.rejects(run(f),/Current publication artifact not found/);assert.deepEqual(f.deletes,[]);
});
test('rollback or newer publication stops deletion',async()=>{
 const f=fixture({changing:true});await assert.rejects(run(f),/Live build changed/);assert.deepEqual(f.deletes,[]);
});
