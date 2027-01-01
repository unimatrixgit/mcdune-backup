import test from 'node:test';import assert from 'node:assert/strict';
import {cleanArtifacts} from '../scripts/manual-ci-cleanup.mjs';
const active='a'.repeat(40),head='b'.repeat(40),old='c'.repeat(40);
function fixture({changing=false,duplicate=false,invalid=false}={}){
 const deleted=[];let liveReads=0;
 const row=id=>({id,run_id:id,name:'DuneRealms-Website',created_at:`2026-10-${String(id).padStart(2,'0')}T00:00:00Z`,size_in_bytes:100});
 const rows=Array.from({length:12},(_,i)=>row(i+1));rows.push({...row(13),name:'DuneKits'});
 const request=async(url,options={})=>{
  if(url.includes('/ci-build.json'))return Response.json({commit:changing&&liveReads++>0?head:active});
  if(url.endsWith('/branches/main'))return Response.json({commit:{id:head}});
  if(url.includes('/actions/artifacts?'))return Response.json(url.endsWith('page=1')?rows:duplicate?[rows[0]]:[]);
  if(options.method==='DELETE'){deleted.push(Number(url.split('/').pop()));return new Response(null,{status:204});}
  const id=Number(url.split('/').pop());return Response.json({status:id===4?'running':'success',commit_sha:invalid?'invalid':id===5?active:id===6?head:old});
 };
 return {deleted,request};
}
const run=(f,dryRun=true)=>cleanArtifacts({token:'fixture',request:f.request,dryRun,now:Date.parse('2026-11-19T00:00:00Z')});
test('preview paginates, protects newest six, live/main and running builds, and never writes',async()=>{const f=fixture(),r=await run(f);assert.deepEqual(r.eligible.map(a=>a.id),[3,2,1]);assert.deepEqual(f.deleted,[]);});
test('apply deletes only eligible artifacts and reports declared byte totals',async()=>{const f=fixture(),r=await run(f,false);assert.deepEqual(f.deleted,[3,2,1]);assert.equal(r.deleted,3);assert.equal(r.deletedBytes,300);});
test('release change prevents deletion',async()=>{const f=fixture({changing:true});await assert.rejects(run(f,false),/Release changed/);assert.deepEqual(f.deleted,[]);});
test('repeated pagination fails closed',async()=>{const f=fixture({duplicate:true});await assert.rejects(run(f,false),/Unstable/);assert.deepEqual(f.deleted,[]);});
test('unverifiable build identities are retained',async()=>{const f=fixture({invalid:true});assert.deepEqual((await run(f,false)).eligible,[]);assert.deepEqual(f.deleted,[]);});
