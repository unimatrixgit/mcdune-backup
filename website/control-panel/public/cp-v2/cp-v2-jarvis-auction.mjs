import {electionDesignStyles} from './cp-v2-promotion-agenda.mjs';
electionDesignStyles();
import {startCPAuthentication} from './cp-v2-auth.mjs';
import {element as el,createCPV2ContentPage} from './cp-v2-page-template.mjs';
import {createUserAPI} from './cp-v2-user-api.mjs';
import {createListingCard} from './cp-v2-exchange-cards.mjs';
const host=document.querySelector('#content'),id=new URL(location.href).searchParams.get('id'),controller=new AbortController(),api=createUserAPI(fetch,controller.signal);let active=true,busy=false,pending=null;
window.addEventListener('pagehide',()=>{active=false;controller.abort();},{once:true});
startCPAuthentication(async()=>{
 for(const selector of ['#portals','#sidebar','#sidebar-right','.mobile-tools'])document.querySelector(selector)?.setAttribute('hidden','');document.querySelector('.layout').style.display='block';
 const frame=createCPV2ContentPage({host,title:'Starport Auction',description:'Review the current bid and reserve funds before confirming your offer.',reload:()=>location.reload()});
 if(!/^[a-f0-9]{8}(?:-[a-f0-9]{4}){3}-[a-f0-9]{12}$/i.test(id||'')){frame.status.textContent='Choose an auction from Starport.';return;}
 async function load(){try{const data=await api.request('/api/jarvis/auction?id='+encodeURIComponent(id));if(!active)return;const auction=data.auction;frame.content.replaceChildren(createListingCard({type:'auction',title:auction.title,image:auction.image,subtitle:'IMPERIAL REGISTER · '+auction.state,message:'Tied election · office appointment by auction',facts:['Highest bid: '+(auction.highestMinor/100).toFixed(2)+' DM','Closes: '+new Date(auction.closesAt).toLocaleString('en-GB'),'Duration: 3 hours']}));frame.status.hidden=true;
 const back=el('a','← Starport Auctions');back.href='https://www.dunerealms.com/exchange.html?type=auctions';
 if(!data.canBid){frame.content.append(el('p',auction.state!=='open'?'Bidding has ended. The recorded outcome is being processed.':'Bidding is restricted to eligible candidates tied in this election.'),back);return;}
 const form=el('form'),accountLabel=el('label','Payment account'),account=el('select'),amountLabel=el('label','Your bid · DM'),amount=el('input'),confirmation=el('label'),check=el('input'),send=el('button','Review bid'),feedback=el('p');form.className='election-form';amount.type='number';amount.min=String(auction.minimumBidMinor/100);amount.step='0.01';amount.required=true;amount.value=amount.min;account.required=true;check.type='checkbox';check.required=true;send.type='submit';feedback.setAttribute('role','status');
 for(const row of data.accounts){const option=el('option',(row.holder||row.name)+' · '+row.number);option.value=row.id;account.append(option);}if(!data.accounts.length){frame.content.append(el('p','No authorised payment account is available.'),back);return;}
 accountLabel.append(account);amountLabel.append(amount);confirmation.append(check,document.createTextNode('Reserve the full bid immediately. If outbid, the reservation is released. The winning amount is paid to Tax.'));form.append(accountLabel,amountLabel,confirmation,send,feedback);frame.content.append(form,back);
 form.onsubmit=async event=>{event.preventDefault();if(busy||!form.reportValidity())return;const raw=amount.value;if(!/^\d+(?:\.\d{1,2})?$/.test(raw)){feedback.textContent='Enter an amount with at most two decimals.';return;}const [whole,fraction='']=raw.split('.'),minor=Number(whole)*100+Number(fraction.padEnd(2,'0'));if(!Number.isSafeInteger(minor)||minor<auction.minimumBidMinor){feedback.textContent='Review the minimum bid.';return;}
  if(!pending){pending={auctionId:id,requestId:crypto.randomUUID(),amountMinor:minor,sourceAccount:account.value,expectedRevision:auction.revision,confirmed:true};send.textContent='Confirm '+(minor/100).toFixed(2)+' DM bid';amount.disabled=account.disabled=check.disabled=true;feedback.textContent='Review your bid above, then confirm. Refresh cancels this review.';return;}
  busy=true;send.disabled=true;try{await api.request('/api/jarvis/auctions/bid',pending);pending=null;await load();}catch(error){if(active){feedback.textContent=error.message+(error.uncertain?' Refresh the auction to verify your bid.':'');if(!error.uncertain){pending=null;amount.disabled=account.disabled=check.disabled=false;send.textContent='Review bid';send.disabled=false;}}}finally{busy=false;}
 };
 }catch(error){if(active){frame.status.hidden=false;frame.status.textContent=error.message;}}}
 await load();
});
