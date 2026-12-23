// Shared server-side calculations. Callers persist the policy version and period
// with the resulting quote/payroll; this module never moves money or sets prices.
export const ECONOMY_POLICY=Object.freeze({
 version:1,moneyExponent:0.25,demandExponent:0.15,demandSmoothing:10,
 dailyPriceStep:0.05,minPriceFactor:0.5,maxPriceFactor:2,
 savingsSensitivityBps:500,loanSensitivityBps:1000,monthlyPayStep:0.05
});
const finite=(n,label,min=0)=>{if(typeof n!=='number'||!Number.isFinite(n)||n<min)throw TypeError('Invalid '+label);return n;};
const integer=(n,label,min=0)=>{finite(n,label,min);if(!Number.isSafeInteger(n))throw TypeError('Invalid '+label);return n;};
const clamp=(n,lo,hi)=>Math.max(lo,Math.min(hi,n));
function bounds(lo,hi){finite(lo,'minimum');finite(hi,'maximum');if(hi<lo)throw TypeError('Invalid bounds');}
function step(current,target,fraction){finite(fraction,'step');if(fraction>=1)throw TypeError('Invalid step');return clamp(target,current*(1-fraction),current*(1+fraction));}
export function economicIndex({circulatingMinor,referenceMinor},policy=ECONOMY_POLICY){
 integer(circulatingMinor,'circulation');integer(referenceMinor,'reference circulation',1);
 finite(policy.moneyExponent,'money exponent');return (circulatingMinor/referenceMinor)**policy.moneyExponent;
}
export function demandFactor({sold,offered},policy=ECONOMY_POLICY){
 integer(sold,'sold');integer(offered,'offered');finite(policy.demandSmoothing,'smoothing',Number.MIN_VALUE);finite(policy.demandExponent,'demand exponent');
 return ((sold+policy.demandSmoothing)/(offered+policy.demandSmoothing))**policy.demandExponent;
}
export function systemPrice({baseMinor,currentMinor,index,demand=1},policy=ECONOMY_POLICY){
 integer(baseMinor,'base price',1);integer(currentMinor,'current price',1);finite(index,'index');finite(demand,'demand');bounds(policy.minPriceFactor,policy.maxPriceFactor);
 const min=Math.max(1,Math.ceil(baseMinor*policy.minPriceFactor)),max=Math.floor(baseMinor*policy.maxPriceFactor);
 if(max<min||currentMinor<min||currentMinor>max)throw TypeError('Current price requires policy migration');
 const target=clamp(baseMinor*index*demand,min,max),value=step(currentMinor,target,policy.dailyPriceStep);
 // Integer minor units must also respect the daily step after rounding.
 const lo=Math.max(min,Math.ceil(currentMinor*(1-policy.dailyPriceStep))),hi=Math.min(max,Math.floor(currentMinor*(1+policy.dailyPriceStep)));
 const result=clamp(Math.round(value),lo,hi);integer(result,'price',1);return result;
}
export function indexedRateBps({baseBps,index,sensitivityBps,minBps,maxBps}){
 integer(baseBps,'base rate');finite(index,'index');integer(sensitivityBps,'sensitivity');bounds(minBps,maxBps);integer(minBps,'minimum');integer(maxBps,'maximum');
 return clamp(Math.round(baseBps+sensitivityBps*(index-1)),minBps,maxBps);
}
export function indexedPay({baseMinor,currentMinor,index},policy=ECONOMY_POLICY){
 integer(baseMinor,'base pay');integer(currentMinor,'current pay');finite(index,'index');
 const value=step(currentMinor,baseMinor*index,policy.monthlyPayStep);
 const result=clamp(Math.round(value),Math.ceil(currentMinor*(1-policy.monthlyPayStep)),Math.floor(currentMinor*(1+policy.monthlyPayStep)));
 integer(result,'pay');return result;
}
