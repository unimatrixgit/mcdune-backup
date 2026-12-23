import test from 'node:test';import assert from 'node:assert/strict';
import {citizenRankVisible} from '../node/citizen-memberships.mjs';
test('Citizen views retain earned tiers, houses, paths and Order membership while excluding staff titles',()=>{
 for(const key of ['user','vip','patron_caravan','patron_guild','patron_grand','council_member'])assert(citizenRankVisible({key,kind:'access'}));
 for(const kind of ['house','office','path','order'])assert(citizenRankVisible({key:'source-role',kind}));
 for(const key of ['org_owner_ceo','org_officer','staff','corestaff','web_dev','game_admin'])assert(!citizenRankVisible({key,kind:'access'}));
});
