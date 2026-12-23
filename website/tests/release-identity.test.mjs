import test from 'node:test';
import assert from 'node:assert/strict';
import {releaseCommitFromModuleUrl} from '../node/release-identity.mjs';
test('publication identity comes only from the exact immutable serving release path',()=>{
 const sha='a'.repeat(40);
 assert.equal(releaseCommitFromModuleUrl('file:///home/dunerealms/apps/dunerealms/releases/ci-'+sha+'/node/server.mjs'),sha);
 for(const path of ['file:///tmp/ci-'+sha+'/node/server.mjs','file:///app/releases/ci-'+sha+'/other/server.mjs','file:///app/releases/ci-bad/node/server.mjs','not-a-url'])assert.equal(releaseCommitFromModuleUrl(path),null);
});
