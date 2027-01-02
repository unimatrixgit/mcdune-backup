import test from 'node:test';
import assert from 'node:assert/strict';
import {readFileSync} from 'node:fs';
import {FORGE_VIEWS,forgeDestination} from '../control-panel/public/cp-v2/cp-v2-forge-pages.mjs';
test('engineering pages open native repository records under fixed DuneGit routes',()=>{
 for(const [view,spec] of Object.entries(FORGE_VIEWS))assert.equal(forgeDestination('https://www.dunerealms.com/git/dev/MC',view),'https://www.dunerealms.com/git/dev/MC/'+spec.path);
 assert.equal(forgeDestination('https://www.dunerealms.com/git/dev/MC/'),'https://www.dunerealms.com/git/dev/MC');
 for(const url of ['https://outside.test/git/dev/MC','https://user:pass@www.dunerealms.com/git/dev/MC','https://www.dunerealms.com/git/dev/MC?redirect=elsewhere','https://www.dunerealms.com/git/dev/MC/extra','https://www.dunerealms.com/git/dev/MC#secret'])assert.throws(()=>forgeDestination(url,'dev-builds'));
 assert.throws(()=>forgeDestination('https://www.dunerealms.com/git/dev/MC','admin'));
});
test('DuneForge dispatches existing engineering records before design prototypes',()=>{
 const source=readFileSync(new URL('../control-panel/public/cp-v2/v2.js',import.meta.url),'utf8');assert.ok(source.indexOf("if(w.id==='forge'){overview.classList")<source.indexOf('if(["realm/companies"'));
 const client=readFileSync(new URL('../control-panel/public/cp-v2/cp-v2-forge-pages.mjs',import.meta.url),'utf8');assert.match(client,/\/api\/git\/me/);assert.match(client,/git\/sso\/start\?return_to=/);assert.doesNotMatch(client,/method:\s*['"]POST/);
});
