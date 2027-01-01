import {mountAuthorisations} from './cp-v2-authorisations.mjs';
import {mountDunemarkCollection} from './cp-v2-dunemark-collection.mjs';
import {mountReserveLedger} from './cp-v2-reserve-ledger.mjs';
import {mountPostbankCredit} from './cp-v2-postbank-credit.mjs';
import {mountPostbankBeneficiaries} from './cp-v2-postbank-beneficiaries.mjs';
import {mountPostbankAdmin} from './cp-v2-postbank-admin.mjs';
import {mountPostbankPayments} from './cp-v2-postbank-payments.mjs';
import {mountPostbankFoundation,FOUNDATION_PAGES} from './cp-v2-postbank-foundation.mjs';
import {createCPV2ContentPage,element as el} from './cp-v2-page-template.mjs';
export const BANK_IMPORTS=Object.freeze({'bank-information':{kind:'foundation'},'bank-overview':{kind:'foundation'},'personal-bank':{kind:'foundation'},'bank-transfers':{kind:'payments'},'bank-statements':{kind:'payments'},'bank-history':{kind:'payments'},'staff-bank':{kind:'admin'}});
const titles={'bank-transfers':'Transfers','bank-statements':'Transactions','bank-history':'Transactions','bank-beneficiaries':'Beneficiaries','loan-centre':'Loans & Grants','bank-loans':'My Credit','loan-administration':'Credit Management','bank-dashboard':'Operations Dashboard','staff-bank':'Treasury Accounts','company-finance':'Business Accounts','bank-audit':'Audit Log'};
function mountBankPageContent(host,id,{fetcher=fetch,accountId=null}={}){
 if(id==='dunemark-collection')return mountDunemarkCollection(host);
 if(id==='bank-authorisations')return mountAuthorisations(host,{fetcher});
 if(id==='federal-reserve')return mountReserveLedger(host,{fetcher});
 if(['loan-centre','bank-loans','loan-administration'].includes(id))return mountPostbankCredit(host,id,{fetcher});
 if(id==='bank-beneficiaries')return mountPostbankBeneficiaries(host,{fetcher});
 if(['bank-dashboard','company-finance','bank-audit','staff-bank'].includes(id))return mountPostbankAdmin(host,id,{fetcher});
 if(['bank-transfers','bank-statements','bank-history'].includes(id))return mountPostbankPayments(host,id,{fetcher,accountId});
 if(FOUNDATION_PAGES.includes(id))return mountPostbankFoundation(host,id,{fetcher});
 const frame=createCPV2ContentPage({host,title:titles[id]||'Bank service',description:'Independent website banking through the central API.',reload:()=>{}});
 frame.status.hidden=true;frame.content.append(el('p','Planned function. No financial operation is available from this placeholder.'));
 const spec=el('pre');spec.textContent=id==='bank-transfers'?'Required: POST /api/bank/transfers\nFields: requestId, sourceAccount, targetAccount, amount, reference, mode, confirmed\nResponse: paymentId, state (queued / posted / rejected)':'Required: GET /api/bank/'+(id==='bank-dashboard'?'admin/overview':'activity')+'\nResponse: authorised bank records';frame.content.append(spec,el('p','No request sent. No fallback to the game bank.'));
 frame.reloadButton.disabled=true;return()=>frame.root.remove();
}
export const mountBankInformation=(host,options)=>mountPostbankFoundation(host,'bank-information',options);

export function mountBankPage(host,id,options={}){const dispose=mountBankPageContent(host,id,options);const footer=el('footer',undefined,'pb-group-footer'),link=el('a');link.href='https://www.dunerealms.com/corrino-group.html';const logo=el('img');logo.src='https://www.dunerealms.com/assets/corrino-group-v4.png';logo.alt='Corrino Group';logo.width=165;logo.height=58;link.append(el('span','Imperial Postbank · Part of'),logo);footer.append(link);host.append(footer);return()=>{if(typeof dispose==='function')dispose();footer.remove();};}
