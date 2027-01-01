import test from 'node:test';import assert from 'node:assert/strict';
import {boardFixture} from './board-runtime-fixture.mjs';
import {openBoardKeyRuntime} from '../node/board-key-runtime.mjs';
test('existing scheduler runtime resolves real deeds, publishes leased key references and repairs native group drift without duplicate boards',async()=>{
 const f=await boardFixture();try{
  const runtime=await openBoardKeyRuntime(f.db,f.keys,{SYSTEM_BOARDS_ENABLED:'1'},{native:f.native,clock:f.now,logger:{warn(){}}});
  const first=await runtime.drain();assert.equal(first.failed,0);assert.equal(first.published,4);assert.equal(f.nativeBoards.size,4);
  const again=await runtime.drain();assert.equal(again.refreshed,0);assert.equal(again.published,0);assert.equal(f.publisherCalls(),1);
  const writes=f.nativeWrites();f.changeNativeGroups();assert.equal((await runtime.drain()).published,4);assert.equal(f.nativeBoards.size,4);assert.equal(f.nativeWrites(),writes,'Native policy repair must not create another forum or key revision');
 }finally{f.db.close();}
});
test('lost native acknowledgement retains jobs, reuses exact native identities and publishes a later company rename on the same key',async()=>{
 const f=await boardFixture();try{
  const runtime=await openBoardKeyRuntime(f.db,f.keys,{SYSTEM_BOARDS_ENABLED:'1'},{native:f.native,clock:f.now,logger:{warn(){}}});f.loseAcknowledgement();
  assert.equal((await runtime.drain()).failed,1);assert.equal(f.nativeBoards.size,4);const identities=[...f.nativeBoards].map(([id,v])=>[id,{...v.native}]);
  f.clock(f.now()+6000);assert.equal((await runtime.drain()).published,4);assert.deepEqual([...f.nativeBoards].map(([id,v])=>[id,v.native]),identities);
  const before=await runtime.boards.read('company',f.companyId);await f.db.query("UPDATE corrino_companies SET name='Changed name' WHERE id=?",[f.companyId]);assert.equal((await runtime.drain()).published,1);
  const after=await runtime.boards.read('company',f.companyId);assert.equal(after.keyId,before.keyId);assert.equal(after.revision,before.revision+1);assert.deepEqual(after.native,before.native);
 }finally{f.db.close();}
});
