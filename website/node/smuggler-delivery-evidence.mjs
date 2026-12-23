// One native contract completion may satisfy at most one stage. This is a
// deterministic projection of verified original activity keys, not a sale.
export const SMUGGLER_DELIVERY_METRIC='pol-smuggler-native-delivery';
export const SMUGGLER_DELIVERY_ISSUER=Object.freeze({issuer:'esmar_tuek'});
const uuid=v=>typeof v==='string'&&/^[a-f0-9]{8}(?:-[a-f0-9]{4}){3}-[a-f0-9]{12}$/i.test(v);
export function smugglerDeliveryReference(input){
 if(!uuid(input.eventId)||!uuid(input.source)||!uuid(input.destination)||input.source.toLowerCase()===input.destination.toLowerCase()||!['spice','water'].includes(input.commodity)||!Number.isSafeInteger(input.amount)||input.amount<1||input.amount>(input.commodity==='spice'?4096:36)||!Number.isSafeInteger(input.distance)||input.distance<64||input.distance>60000000||typeof input.opposed!=='boolean')throw TypeError('Invalid completed native delivery');
 if(input.startedAt!==undefined&&(!Number.isSafeInteger(input.startedAt)||input.startedAt<=0||!Number.isSafeInteger(input.occurredAt)||input.startedAt>input.occurredAt||input.occurredAt-input.startedAt>30*60000+30000))throw TypeError('Invalid original contract start');
 return `smuggler:${input.eventId.toLowerCase()}:${input.commodity}:${input.amount}:${input.distance}:${input.opposed?1:0}${input.startedAt===undefined?'':':'+input.startedAt}`;
}
export function parseSmugglerDelivery(reference){const m=/^smuggler:([a-f0-9-]{36}):(spice|water):([1-9]\d{0,3}):([1-9]\d{0,7}):([01])(?::([1-9]\d{0,15}))?$/.exec(reference||'');if(!m||!uuid(m[1]))return null;const amount=Number(m[3]),distance=Number(m[4]),startedAt=m[6]?Number(m[6]):null;if(amount>(m[2]==='spice'?4096:36)||distance<64||distance>60000000||startedAt!==null&&!Number.isSafeInteger(startedAt))return null;return {eventId:m[1],commodity:m[2],amount,distance,opposed:m[5]==='1',startedAt};}
export function deriveSmugglerDeliveryObjectives(receipts){
 const totals=new Map(),seen=new Set();let stage=0,ghost=0;
 const metrics=['pol-sealed-cargo','pol-restricted-delivery','pol-alternate-route','pol-opposed-delivery','pol-ghost-cargo'];
 for(const receipt of [...receipts].sort((a,b)=>a.occurredAt-b.occurredAt||a.eventId.localeCompare(b.eventId))){const d=parseSmugglerDelivery(receipt.reference);if(!d||d.eventId!==receipt.eventId||seen.has(d.eventId))continue;seen.add(d.eventId);
  if(stage<3){totals.set(metrics[stage],1);stage++;continue;}
  if(stage===3){if(d.opposed){totals.set(metrics[stage],1);stage++;}continue;}
  if(d.distance>=128){ghost++;totals.set(metrics[4],ghost);}
 }
 return totals;
}
