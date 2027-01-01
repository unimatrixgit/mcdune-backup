import {identity} from '../node/auth.mjs';
import {validUuid} from '../node/game-link.mjs';
import {BankError} from '../node/postbank-service.mjs';
/** Browser authentication never substitutes a client-supplied game identity. */
export function createExchangePurchase(db,runtime,{origin='https://cp.dunerealms.com',identify=identity}={}){return async request=>{
 const reply=(body,status=200)=>Response.json(body,{status,headers:{'Cache-Control':'private, no-store'}});
 if(request.method!=='POST')return reply({message:'Method not allowed.'},405);
 if(request.headers.get('origin')!==new URL(origin).origin)return reply({message:'Invalid request origin.'},403);
 if(!/^application\/json(?:;|$)/i.test(request.headers.get('content-type')||''))return reply({message:'JSON required.'},415);
 const user=await identify(request,db);if(!user)return reply({message:'Sign in first.'},401);
 let input;try{const text=await request.text();if(Buffer.byteLength(text)>4096)return reply({message:'Purchase request too large.'},413);input=JSON.parse(text);}catch{return reply({message:'Invalid purchase request.'},400);}
 const fields=['action','requestId','listingId','amount','priceMinor','confirmed',...(input?.action==='buy_resell'?['resalePriceMinor']:[])];
 const price=v=>Number.isSafeInteger(v)&&v>=1&&v<=100000000;
 if(!input||typeof input!=='object'||Array.isArray(input)||Object.keys(input).length!==fields.length||!fields.every(k=>Object.hasOwn(input,k))||!['buy','buy_resell'].includes(input.action)||!validUuid(input.requestId)||!/^[1-9]\d{0,17}$/.test(input.listingId)||!Number.isInteger(input.amount)||input.amount<1||input.amount>64||!price(input.priceMinor)||input.confirmed!==true||input.action==='buy_resell'&&(!price(input.resalePriceMinor)||input.resalePriceMinor<=input.priceMinor))return reply({message:'Review the item, quantity, purchase price and resale price.'},400);
 try{return reply({ok:true,...await runtime.purchaseFor(user,input)});}catch(error){return reply({message:error instanceof BankError?error.message:'Purchase could not be confirmed. Retry with the same purchase reference.'},error instanceof BankError?error.status||409:503);}
};}
