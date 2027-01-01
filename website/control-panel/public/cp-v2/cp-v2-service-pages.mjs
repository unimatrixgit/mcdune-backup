import {mountReadRegister} from './cp-v2-read-register.mjs';
import {BUREAU_READS} from './cp-v2-bureau-data.mjs';

// These pages use the approved V2 template. A missing service stays visibly
// planned; future adapters replace the tab contract, not the page or its menu.
export const SERVICE_PAGES=Object.freeze({
 'kit-publishing':{
  title:'Kit Publications',description:'Review published designs, prepare release checks and keep publication history.',artwork:'nav-manual-v2.webp',
  tabs:[
   {id:'published',label:'Published catalogue',description:'Current catalogue returned by the existing kit service. This is not an unpublished-draft register.',artwork:'nav-manual-v2.webp',...BUREAU_READS['server-kits'][0]},
   {id:'publication-review',label:'Publication review',description:'Publication requests and approval checks will appear here.',columns:['Request','Kit','Revision','Requested by','Review state'],actions:['Review publication','Approve revision'],pending:'PLANNED · A staff-scoped publication queue and versioned approval service are not connected. Existing kits cannot be published, replaced or withdrawn here.'},
   {id:'publication-history',label:'Version history',description:'An immutable history of published kit revisions.',columns:['Kit','Revision','Published by','Published at','Reference'],pending:'PLANNED · Publication history needs a staff-scoped audit service. Catalogue entries are not treated as proof of publication history.'}
  ]
 },
 'kit-claims':{
  title:'Claim Registry',description:'A dedicated staff workspace for claim requests, delivery history and reconciliation.',artwork:'nav-manual-v2.webp',
  tabs:[
   {id:'claim-requests',label:'Claim requests',description:'Staff-authorised requests for kit delivery.',columns:['Claim reference','Recipient','Kit','Submitted','State'],actions:['Inspect claim'],pending:'PLANNED · The staff claim queue is not connected. Personal order receipts are private and are not substituted for a network-wide claim register.'},
   {id:'claim-history',label:'Claim history',description:'Completed or rejected claims and their recorded outcomes.',columns:['Claim reference','Recipient','Kit','Outcome','Completed'],pending:'PLANNED · Claim history requires an authorised, paginated staff service. No claims or delivery outcomes are fabricated.'},
   {id:'delivery-reconciliation',label:'Delivery reconciliation',description:'Match a claim to its payment receipt and game delivery result.',columns:['Claim reference','Receipt','Delivery reference','Server','Result'],actions:['Check delivery','Retry delivery'],pending:'PLANNED · Delivery verification and retries require the existing fulfilment safeguards. No redeem codes are displayed or consumed, and no in-game items are issued from this preview.'}
  ]
 },
 'shop-admin':{
  title:'Merchant Directorate',description:'Merchant oversight, shop approvals and sales administration in the Imperial Bureau.',artwork:'nav-exchange-v2.webp',
  tabs:[
   {id:'merchant-directory',label:'Merchant directory',description:'Registered merchants, their shops and current standing.',columns:['Merchant','Shop','Operator','Standing','Updated'],actions:['Inspect merchant'],pending:'PLANNED · A verified merchant directory service is not connected. Company registration is not proof of merchant approval.'},
   {id:'shop-approvals',label:'Shop approvals',description:'A separate review queue for merchant applications and shop changes.',columns:['Application','Merchant','Requested change','Submitted','Review state'],actions:['Review application','Approve shop'],pending:'PLANNED · Approval mutations remain disabled until their permission checks, conflict handling and audit contract are available.'},
   {id:'sales-administration',label:'Sales administration',description:'Authorised shop sales oversight and receipt reconciliation.',columns:['Order reference','Merchant','Buyer','Payment state','Delivery state'],actions:['Inspect order'],pending:'PLANNED · Staff sales access requires a verified read contract. This page does not expose personal receipts, create orders, refund payments or change deliveries.'}
  ]
 }
});
export function mountBureauServicePage(host,id,options){
 const spec=SERVICE_PAGES[id];if(!spec)throw Error('Unknown Bureau service page');
 return mountReadRegister(host,spec,options);
}
