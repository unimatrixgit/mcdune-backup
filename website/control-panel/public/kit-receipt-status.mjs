// The game, not the website, confirms kit delivery.
export function kitReceiptStatus(order){
 const status=typeof order?.status==='string'?order.status.toLowerCase():'';
 if(status==='delivered')return {label:'Delivered',description:'Delivery confirmed by the game.',canRedeem:false};
 if(['claimed','redeemed','queued','pending_delivery'].includes(status))return {label:'Delivery pending',description:'Claimed or queued; awaiting game confirmation.',canRedeem:false};
 if(['pending','purchased','issued','unclaimed'].includes(status))return {label:'Awaiting redemption',description:'Use your private code to request delivery.',canRedeem:true};
 return {label:'Status unavailable',description:'Check your receipt before retrying.',canRedeem:false};
}
export function groupKitReceipts(orders){
 if(!Array.isArray(orders))throw Error('Kit receipts are temporarily unavailable.');
 const purchases=[],sales=[];
 for(const order of orders){
  if(!order||typeof order!=='object'||Array.isArray(order))continue;
  if(order.side==='buyer'||order.side==='buy'||order.side==='purchase')purchases.push(order);
  else if(order.side==='seller'||order.side==='sell'||order.side==='sale')sales.push(order);
 }
 return {purchases,sales};
}
// Optional metadata is displayed only when the native receipt actually supplies it.
export function kitReceiptMetadata(order){
 const details=[];
 if(typeof order?.orderId==='string'&&/^[a-z0-9][a-z0-9_-]{0,63}$/i.test(order.orderId))details.push('Order: '+order.orderId);
 if(typeof order?.createdAt==='string'&&/^\d{4}-\d\d-\d\dT\d\d:\d\d:\d\d(?:\.\d+)?(?:Z|[+-]\d\d:\d\d)$/.test(order.createdAt)){
  const timestamp=Date.parse(order.createdAt);
  if(Number.isFinite(timestamp)&&new Date(timestamp).toISOString().startsWith(order.createdAt.slice(0,10)))details.push('Purchased: '+new Date(timestamp).toISOString());
 }
 return details;
}
