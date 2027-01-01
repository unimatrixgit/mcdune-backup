import test from 'node:test';import assert from 'node:assert/strict';
import {POLICY_OFFICES} from '../control-panel/public/cp-v2/cp-v2-policy-catalogue.mjs';
import {policyActions} from '../control-panel/public/cp-v2/cp-v2-politics-decisions.mjs';
import {politicalRoute} from '../control-panel/public/cp-v2/cp-v2-politics-navigation.mjs';
import {governmentRoute} from '../web/government-cp.js';
test('five office catalogues retain the 60 proposed actions and both route layers agree',()=>{
 assert.equal(POLICY_OFFICES.length,5);for(const office of POLICY_OFFICES){assert.equal(office.actions.length,12);const page='decisions-'+office.id;assert.deepEqual(politicalRoute('#decisions/'+page),{tab:'decisions',page});assert.equal(governmentRoute('#decisions/'+page),'decisions/'+page);assert.equal(new Set(office.actions.map(a=>a.id)).size,12);}
 assert.equal(policyActions('emperor','economic','tariff')[0].title,'Imperial Tariff');assert.equal(policyActions('emperor','communal','tariff').length,0);
});
