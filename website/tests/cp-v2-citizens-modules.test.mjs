import test from 'node:test';import assert from 'node:assert/strict';import {readFileSync} from 'node:fs';
const source=readFileSync(new URL('../control-panel/public/cp-v2/citizens-registry.mjs',import.meta.url),'utf8');
test('Citizens Registry has separate illustrated modules and real API controls',()=>{
 for(const text of ['Citizen Directory','Citizen Profile','Account Integrations','Register Citizen','moduleCard(','citizen-sort','function selectCitizen','view=accounts&page=','await navigator.clipboard.writeText'])assert.ok(source.includes(text),text);
 assert.match(source,/submit.disabled=true/);assert.doesNotMatch(source,/innerHTML\s*=/);
});
