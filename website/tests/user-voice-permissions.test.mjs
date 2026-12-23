import test from 'node:test';
import assert from 'node:assert/strict';
import {USER_VOICE_NODES,voicePermissions} from '../node/user-voice-permissions.mjs';
import {GAME_CATALOG,validateGameNodes} from '../node/game-ranks.mjs';
test('voice addition preserves existing permissions and is replay safe',()=>{const existing=['duneess.basics','dune.quests.view'];const result=voicePermissions(existing);assert.deepEqual(result,[...existing,...USER_VOICE_NODES]);assert.deepEqual(voicePermissions(result),result);assert.deepEqual(existing,['duneess.basics','dune.quests.view']);});
test('only three non-administrative nodes are registered for ordinary users',()=>{assert.deepEqual(GAME_CATALOG.nodes.filter(n=>n.node.startsWith('voicechat.')).map(n=>n.node),USER_VOICE_NODES);assert.ok(validateGameNodes(USER_VOICE_NODES,'user'));assert.equal(validateGameNodes(['voicechat.admin'],'user'),false);assert.equal(validateGameNodes(['voicechat.*'],'user'),false);for(const node of USER_VOICE_NODES)assert.equal(GAME_CATALOG.suggestedRoles.find(r=>r.id==='user').permissions[node],true);});
