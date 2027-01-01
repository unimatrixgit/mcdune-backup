import test from 'node:test';import assert from 'node:assert/strict';
import {PANEL_CSP,PANEL_SERVICE_CSP,COMPANY_CSP} from '../control-panel/server.mjs';
import {NATIVE_SERVICES} from '../control-panel/public/cp-v2/cp-v2-native-services.mjs';
test('forum SSO can return through the account panel inside every official organisation portal',()=>{
 const ancestors=policy=>policy.split(';').find(d=>d.trim().startsWith('frame-ancestors ')).trim().split(/\s+/).slice(1);
 const expected=["'self'",'https://www.dunerealms.com','https://dunerealms.com','https://clans.dunerealms.com','https://corp.dunerealms.com','https://pol.dunerealms.com'];
 for(const policy of [PANEL_CSP,PANEL_SERVICE_CSP,COMPANY_CSP])assert.deepEqual(ancestors(policy),expected);
 for(const id of ['clan-boards','company-boards','election-boards'])assert.equal(new URL(NATIVE_SERVICES[id].bootstrapUrl).origin,'https://forums.dunerealms.com');
 const frames=COMPANY_CSP.split(';').find(d=>d.trim().startsWith('frame-src ')).trim().split(/\s+/).slice(1);
 assert(frames.includes('https://forums.dunerealms.com'),'The company shell must allow the forum iframe before SSO can begin.');
 assert(frames.includes("'self'"),'Native account tools must remain embeddable.');
 assert.match(PANEL_SERVICE_CSP,/object-src 'none'/);assert.doesNotMatch(PANEL_SERVICE_CSP,/\*/);
});
