import {mountWarPlanning} from './cp-v2-war-planning.mjs';
import {mountWarExchange} from './cp-v2-war-exchange.mjs';
import {mountKitsetBuilder} from './cp-v2-kitset-builder.mjs';
import {mountClientClans} from './cp-v2-client-clans.mjs';
import {mountClanRebellions} from './cp-v2-rebellions.mjs';
import {mountProgressionDesign} from './cp-v2-progression.mjs';
import {mountRealmEvents} from './cp-v2-events.mjs';
import {mountElectionDesign,mountAdvertisingDesign} from './cp-v2-election-design.mjs';
import {mountExchangeDesign} from './cp-v2-exchange-design.mjs';
import {mountPatronage} from './cp-v2-patronage.mjs';
import {mountClaims} from './cp-v2-claims.mjs';
import {mountClanBank} from './cp-v2-clan-bank.mjs';
import {element as el} from './cp-v2-page-template.mjs';
import {mountNativeService} from './cp-v2-native-services.mjs';
import {mountUserPage} from './cp-v2-user-pages.mjs';
export function mountPlayWorkspace(host,workspace,id,options={}){
 if(workspace==='clan'&&id==='clan-campaigns')return mountWarPlanning(host,{kind:'clan',scopeId:options.accountId||null});
 if(workspace==='clan'&&id==='clan-war-exchange')return mountWarExchange(host,{kind:'clan',scopeId:options.accountId||null,fetcher:options.fetcher||fetch});
 if(workspace==='clan'&&id==='clan-decisions')return mountProgressionDesign(host,{context:'clan',organisation:options.accountId?{id:options.accountId}:null,initialView:'decisions'});
 if(workspace==='quests'||workspace==='clan'&&id==='clan-quests')return mountProgressionDesign(host,{organisation:workspace==='clan'&&options.accountId?{id:options.accountId}:null,context:workspace==='clan'?'clan':'personal',dashboard:workspace==='quests'});
 if(workspace==='events'||workspace==='clan'&&id==='clan-events')return mountRealmEvents(host,{kind:workspace==='clan'?'clan':null,fetcher:options.fetcher||fetch});
 if(workspace==='clan'&&id==='clan-tailor')return mountKitsetBuilder(host,{fetcher:options.fetcher||fetch,ownerScope:{kind:'clan',id:options.accountId}});
 if(workspace==='clan'&&id==='clan-elections')return mountElectionDesign(host,{context:'clan'});
 if(workspace==='clan'&&id==='clan-advertising')return mountAdvertisingDesign(host,{context:'clan'});
 if(workspace==='clan'){if(['clan-shop','clan-listings','clan-post-listing'].includes(id))return mountExchangeDesign(host,{context:'clan',organisationScope:options.accountId?{kind:'clan',id:options.accountId}:null,view:id==='clan-listings'?'mine':id==='clan-post-listing'?'post':'browse',fetcher:options.fetcher||fetch});if(id==='clan-boards')return mountNativeService(host,'clan-boards',{...options,organisationId:options.accountId,singleHeading:true});if(id==='clan-patronage')return mountPatronage(host,{fetcher:options.fetcher||fetch,sellDeed:options.sellDeed??null});if(id==='clan-claims')return mountClaims(host,{kind:'clan',fetcher:options.fetcher||fetch,clanId:options.accountId||new URLSearchParams(location.hash.split('?')[1]||'').get('clientclan')||null});if(id==='clan-subhouses')return mountClientClans(host,{fetcher:options.fetcher||fetch,clanId:options.accountId||new URLSearchParams(location.hash.split('?')[1]||'').get('clientclan')||null});if(id==='clan-bank')return mountClanBank(host,options);
  const registry={'clan-overview':'overview','clan-roster':'roster','clan-requests':'requests','clan-settings':'settings','clan-directory':'directory'};
  if(registry[id])return mountNativeService(host,'clans',{...options,organisationId:options.accountId||new URLSearchParams(location.hash.split('?')[1]||'').get('clientclan')||undefined,singleHeading:true,initialTab:registry[id]});
  if(id==='clan-mail')return mountNativeService(host,'shared-inbox',{...options,singleHeading:true,initialTab:'clan-inbox'});
  const operations={'clan-shop':'clan-shops','clan-tailor':'clan-kits','clan-bank':'clan-bank'};
  if(operations[id])return mountNativeService(host,'clan-operations',{...options,singleHeading:true,initialTab:operations[id]});
 }
 if(workspace==='kits'&&id==='kits-exchange')return mountUserPage(host,'kits-exchange',options);
 const panel=el('section',undefined,'cp-play-placeholder');
 panel.append(el('h2',workspace==='events'?'Events & gatherings':id==='clan-quests'?'Clan expeditions':'Clan campaigns'),el('p',workspace==='events'?'The event calendar will appear here when events are published.':id==='clan-quests'?'Shared clan quests and expedition tracking are not available yet. Your personal assignments remain in the Quests workspace.':'Clan campaign management is not available yet. Your existing clan roster, tailor, shop and correspondence remain available in the side menus.'),el('strong','Coming later'));
 host.replaceChildren(panel);return()=>panel.remove();
}
