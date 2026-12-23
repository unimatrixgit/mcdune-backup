import test from 'node:test';
import assert from 'node:assert/strict';
import {createGameTickets} from '../control-panel/game-tickets.mjs';
test('technical and development ticket views use their native department scopes',async()=>{
 for(const [node,expected]of [['web.tickets.network',['Network staff','Maintenance']],['web.tickets.dev',['Dev team']],['web.tickets.support',['Support']],['web.tickets.sales',['Sales']]]){
  let bindings;
  const db={prepare(sql){return{bind(...args){if(sql.includes('agent.username'))bindings=args;return this;},async first(){return{id:'00000000-0000-4000-8000-000000000001'};},async all(){return{results:[]};}};}};
  const api=createGameTickets(db,{GAME_LINK_SECRET:'department-scope-test-secret-123456789'},{access:async()=>({nodes:['web.tickets.staff',node]})});
  const response=await api(new Request('https://cp.dunerealms.com/api/game/tickets',{method:'POST',headers:{authorization:'Bearer department-scope-test-secret-123456789','content-type':'application/json'},body:JSON.stringify({uuid:'00000000-0000-4000-8000-000000000001',view:'staff'})}));
  assert.equal(response.status,200);assert.deepEqual(bindings.slice(1),expected);
 }
});
