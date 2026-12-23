import {element as el} from './cp-v2-page-template.mjs';
import {createUserAPI} from './cp-v2-user-api.mjs';

// Project confirmed descendants from the same network used by public profiles.
// A purchased offer awaiting settlement is not yet a client-clan relationship.
export function clientClanRows(network,clanId){
 if(!network||!Array.isArray(network.nodes)||!Array.isArray(network.edges))throw Error('The clan network is unavailable.');
 const nodes=new Map(network.nodes.map(n=>[n.id,n])),root='clan:'+clanId;
 if(!nodes.has(root))throw Error('The selected clan is missing from its network.');
 const seen=new Set([root]),queue=[{id:root,depth:0}],rows=[];
 for(let i=0;i<queue.length;i++){
  const parent=queue[i];for(const edge of network.edges.filter(e=>e.from===parent.id)){
   const node=nodes.get(edge.to);if(!node||seen.has(node.id))continue;seen.add(node.id);
   const depth=parent.depth+1;queue.push({id:node.id,depth});
   if(node.kind==='clan')rows.push({...node,depth,parentName:nodes.get(parent.id)?.name||'',direct:parent.id===root});
  }
 }
 return rows.sort((a,b)=>a.depth-b.depth||a.name.localeCompare(b.name));
}

export function mountClientClans(host,{fetcher=fetch,clanId=null}={}){
 const controller=new AbortController(),api=createUserAPI(fetcher,controller.signal);let active=true,busy=false;
 const root=el('section',undefined,'client-clans'),css=el('link');css.rel='stylesheet';css.href=new URL('./cp-v2-client-clans.css',import.meta.url).href;root.append(css);
 const hero=el('div',undefined,'client-clans-hero'),seal=el('img'),copy=el('div');seal.src='https://cp.dunerealms.com/assets/organisation-deed-keys-v1.png';seal.alt='';
 const heading=el('h2','Client clans');copy.append(el('small','THE REGISTER OF ALLEGIANCE'),heading,el('p','Every client clan beneath your banner, from direct subhouses to their own sworn households.'));hero.append(seal,copy);root.append(hero);
 const toolbar=el('div',undefined,'client-clans-tools'),search=el('input'),refresh=el('button','Refresh register');search.disabled=true;search.type='search';search.placeholder='Find a clan or local ruler';search.setAttribute('aria-label','Search client clans');refresh.type='button';toolbar.append(search,refresh);
 const status=el('p','Opening the deed network…','client-clans-status');status.setAttribute('role','status');const stats=el('div',undefined,'client-clans-stats'),cards=el('div',undefined,'client-clans-cards');root.append(toolbar,status,stats,cards);host.replaceChildren(root);
 let rows=[],directory=new Map(),selected=null,managedIds=new Set();
 function render(){
  const query=search.value.trim().toLowerCase(),visible=rows.filter(r=>[r.name,directory.get(r.id.slice(5))?.owner_name,directory.get(r.id.slice(5))?.owner_username,r.parentName].join(' ').toLowerCase().includes(query));
  cards.replaceChildren();for(const row of visible){
   const record=directory.get(row.id.slice(5)),card=el('article',undefined,'client-clan-card'),top=el('div',undefined,'client-clan-card-top'),art=el('img');art.src=row.image;art.alt='';art.loading='lazy';
   const name=el('div'),badge=el('span',row.direct?'Direct allegiance':'Sworn subhouse','client-clan-badge');name.append(badge,el('h3',row.name),el('small',record?.tag?'['+record.tag+']':''));top.append(art,name);
   const facts=el('dl');for(const [label,value]of [['Sworn to',row.parentName],['Local ruler',record?.owner_name||record?.owner_username||'Not recorded'],['Members',record?String(record.member_count):'Not recorded'],['Standing','Confirmed deed']])facts.append(el('dt',label),el('dd',value));
   const link=el('a','View clan →');link.href=row.url;link.target='_top';card.append(top,facts,link);if(managedIds.has(row.id.slice(5))){const manage=el('a','Manage clan →');manage.href='#clan/clan-overview/'+encodeURIComponent(row.id.slice(5));manage.className='client-clan-manage';card.append(manage);}cards.append(card);
  }
  if(!visible.length)cards.append(el('p',rows.length?'No client clans match your search.':'No confirmed client clans are registered beneath this banner.','client-clans-empty'));
  status.textContent=visible.length+' of '+rows.length+' client clans';
 }
 async function load(){if(busy)return;busy=true;refresh.disabled=true;search.disabled=true;status.textContent='Reading confirmed deed relations…';try{
  const [registry,workspaces]=await Promise.all([api.request('/api/clans'),api.request('/api/clans/workspace')]);if(!active)return;managedIds=new Set(workspaces.clans.filter(c=>c.canManage).map(c=>c.id));const id=clanId||registry.membership?.clan_id;
  if(!id){stats.replaceChildren();cards.replaceChildren(el('p','Join or select a clan to open its client register.','client-clans-empty'));status.textContent='No clan selected.';return;}
  directory=new Map(registry.clans.map(c=>[c.id,c]));selected=directory.get(id);heading.textContent=selected?.name?selected.name+' · Client clans':'Client clans';
  const data=await api.request('/api/network/layout?kind=clan&id='+encodeURIComponent(id));if(!active)return;rows=clientClanRows(data.network,id);search.disabled=false;
  stats.replaceChildren();for(const [value,label]of [[rows.length,'Client clans'],[rows.filter(r=>r.direct).length,'Direct allegiances'],[rows.reduce((total,r)=>total+Number(directory.get(r.id.slice(5))?.member_count||0),0),'Members across client clans']]){const item=el('div');item.append(el('strong',String(value)),el('span',label));stats.append(item);}render();
 }catch(error){if(active){status.textContent=error.message;cards.replaceChildren(el('p','The register could not be refreshed. No relationship has been changed.','client-clans-empty'));}}finally{busy=false;if(active)refresh.disabled=false;}}
 search.oninput=render;refresh.onclick=load;void load();return()=>{active=false;controller.abort();root.remove();};
}
