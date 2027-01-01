export const kitAvailable=r=>r?.purchaseAvailable===true||(r?.purchaseAvailable===undefined&&r?.commerceKind==='personal_sale');
export const KIT_QUALITIES=['common','uncommon','rare','very_rare','legendary'];
export function kitDirectory(listings,{query='',category='all',quality='',availability='',sort='sales',page=1,pageSize=12}={}){
 const q=query.trim().toLowerCase();
 const rows=listings.map((r,index)=>({...r,index})).filter(r=>(category==='all'||(category==='clan'?r.shopType==='clan':r.commerceKind===category&&r.shopType!=='clan'))&&(!quality||r.quality===quality)&&(!availability||(availability==='available'?kitAvailable(r):!kitAvailable(r)))&&[r.name,r.sellerName,r.ownerName,r.quality,...(r.lore||[])].join(' ').toLowerCase().includes(q));
 rows.sort(sort==='sales'?(a,b)=>Number(b.completedSales||0)-Number(a.completedSales||0)||a.index-b.index:sort==='low'?(a,b)=>a.priceCents-b.priceCents||a.index-b.index:sort==='high'?(a,b)=>b.priceCents-a.priceCents||a.index-b.index:sort==='name'?(a,b)=>a.name.localeCompare(b.name): (a,b)=>a.index-b.index);
 const pages=Math.max(1,Math.ceil(rows.length/pageSize)),current=Math.max(1,Math.min(pages,Number.isInteger(page)?page:1));
 return {rows:rows.slice((current-1)*pageSize,current*pageSize),total:rows.length,page:current,pages};
}
