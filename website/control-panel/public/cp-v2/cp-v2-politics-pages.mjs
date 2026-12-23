import {mountNaibCouncil} from './cp-v2-naib-council.mjs';
import {mountVotingDirectory} from './cp-v2-voting-directory.mjs';
import {mountNativeService} from './cp-v2-native-services.mjs';
import {createCPV2Page,element as el} from './cp-v2-page-template.mjs';
import {createUserAPI} from './cp-v2-user-api.mjs';
export const POLITICS_PAGES=Object.freeze({'landsraad':'Landsraad Assembly','council-motd':'Proclamations','house-elections':'House Elections','imperial-elections':'Emperor Elections','applications':'Election Applications','electoral-roll':'Electoral Roll','formal-council':'Faction Council','imperial-command':'Imperial Council','imperial-water':'Water Rights','imperial-spice':'Spice Rights'});
export function mountPoliticsPage(host,id,{fetcher=fetch}={}){
 if(id==='election-arrakis')return mountNaibCouncil(host);
 if(id==='all-applications'||id.startsWith('candidates-')||id.startsWith('election-'))return mountVotingDirectory(host,id==='all-applications'?'':id.replace(/^(candidates-|election-)/,''));
 if(Object.hasOwn(POLITICS_PAGES,id))return mountNativeService(host,'politics',{fetcher,singleHeading:true,title:POLITICS_PAGES[id],initialTab:id});
 if(id!=='politics-overview')throw Error('Unknown political workspace.');
 const controller=new AbortController(),api=createUserAPI(fetcher,controller.signal);let active=true;
 const body=el('section'),status=el('p','Opening your verified political record…'),cards=el('div',undefined,'alpha-stats'),refresh=el('button','Refresh');refresh.type='button';status.setAttribute('role','status');const publicRegister=el('a','Public Government & Offices →');publicRegister.href='https://www.dunerealms.com/government.html';body.append(publicRegister,status,cards,refresh);
 const {root}=createCPV2Page({shellHost:host,title:'Realm & Politics',description:'Your House, the Imperial offices and the existing election chambers.',artwork:'seals/office-landsraad.png',tabs:[{id:'political-record',label:'Your political record',content:body}]});host.replaceChildren(root);
 async function load(){refresh.disabled=true;cards.replaceChildren();try{const session=await api.request('/api/auth/session');if(!session.user?.permissions?.includes('web.menu.game'))throw Error('Game account access is required.');const data=await api.request('/api/politics/preview');if(!active)return;for(const [label,value]of [['Minecraft identity',data.linked?'Linked':'Not linked'],['House',data.faction||'No confirmed faction'],['Imperial office',data.officeStatus!=='verified'?'Unavailable':data.emperor===true?'Emperor':'Not held'],['House leadership',data.officeStatus!=='verified'?'Unavailable':data.houseLeader===true?'House leader':'Not held']]){const card=el('article',undefined,'alpha-stat');card.append(el('small',label),el('strong',value));cards.append(card);}status.textContent='Account and office status returned by the existing political service. Election results and counts remain in their respective chambers.';}catch(error){if(active)status.textContent=error.message;}finally{if(active)refresh.disabled=false;}}
 refresh.onclick=()=>void load();void load();return()=>{active=false;controller.abort();root.remove();};
}
