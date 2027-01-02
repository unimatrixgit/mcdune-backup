import test from 'node:test';
import assert from 'node:assert/strict';
import {createCodexProofs} from '../node/codex-proofs.mjs';
const instanceId='12345678-1234-4234-8234-123456789abc';
const old='11'.repeat(32),next='22'.repeat(32);
const codec=(activeKeyId='s1',keys={s1:old},environment='production')=>createCodexProofs({environment,activeKeyId,keys});
test('rotation retains old proof verification and issues under the new key',()=>{
 const proof=codec().issue({instanceId,revision:1});
 const rotated=codec('s2',{s1:old,s2:next});
 assert.equal(rotated.verify(proof).keyId,'s1');
 assert.equal(rotated.verify(rotated.issue({instanceId,revision:2})).keyId,'s2');
 assert.throws(()=>codec('s2',{s2:next}).verify(proof));
});
test('test proofs cannot cross into production even with the same key',()=>{
 const proof=codec('s1',{s1:old},'test').issue({instanceId,revision:1});
 assert.throws(()=>codec().verify(proof));
});
test('changed identity or revision cannot retain a valid proof',()=>{
 const c=codec(),proof=c.issue({instanceId,revision:1}),parts=proof.split('.');
 const payload=JSON.parse(Buffer.from(parts[1],'base64url').toString());payload.revision=2;
 parts[1]=Buffer.from(JSON.stringify(payload)).toString('base64url');assert.throws(()=>c.verify(parts.join('.')));
 assert.throws(()=>c.verify(proof+'.extra'));
 assert.throws(()=>c.issue({instanceId,revision:0}));
 assert.throws(()=>c.verify('x'.repeat(1025)));
});
test('proof discloses only instance identity and revision, never signing material',()=>{
 const c=codec(),proof=c.issue({instanceId,revision:3});
 assert.deepEqual(c.verify(proof),{v:1,environment:'production',instanceId,revision:3,keyId:'s1'});
 assert.equal(proof.includes(old),false);
 assert.throws(()=>codec('missing'));
 assert.throws(()=>codec('s1',{s1:'weak'}));
});
