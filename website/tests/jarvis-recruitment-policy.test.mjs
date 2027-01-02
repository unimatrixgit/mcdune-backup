import test from 'node:test';import assert from 'node:assert/strict';
import {clanRecruitmentQuote} from '../node/jarvis-recruitment-policy.mjs';
test('recruitment prices use integer minor units and increase with occupied members, while Basic stays free',()=>{
 for(const [charterKind,limit]of [['basic',5],['original',25],['royal',50]])for(let memberCount=0;memberCount<=limit+1;memberCount++){
  const q=clanRecruitmentQuote({charterKind,memberCount});assert.equal(q.unitPriceMinor,charterKind==='basic'?0:1000+25*memberCount);assert.equal(q.availablePlaces,Math.max(0,limit-memberCount));assert.equal(q.recruitmentOpen,memberCount<limit);assert.equal(q.memberLimit,limit);
 }
 assert.equal(clanRecruitmentQuote({charterKind:'original',memberCount:20}).unitPriceMinor,1500);
 assert.equal(clanRecruitmentQuote({charterKind:'royal',memberCount:40}).unitPriceMinor,2000);
 assert.equal(clanRecruitmentQuote({charterKind:'basic',memberCount:1}).availablePlaces,4);
});
test('protected institutions do not expose ordinary recruitment and malformed state cannot create a free quote',()=>{
 const q=clanRecruitmentQuote({charterKind:'royal',memberCount:1,protectedInstitution:true,institutionLimit:5});assert.equal(q.unitPriceMinor,null);assert.equal(q.availablePlaces,0);assert.equal(q.recruitmentOpen,false);
 for(const memberCount of [-1,1.5,'20',NaN,Infinity])assert.throws(()=>clanRecruitmentQuote({charterKind:'original',memberCount}));
 assert.throws(()=>clanRecruitmentQuote({charterKind:'forged',memberCount:1}));
});
