import {createProgressionDialog} from './cp-v2-progression-dialog.mjs';
import {element as el} from './cp-v2-page-template.mjs';
import {POLICY_OFFICES,POLICY_CATEGORIES} from './cp-v2-policy-catalogue.mjs';
export function policyActions(office,category,query=''){
 const q=query.trim().toLowerCase();return (POLICY_OFFICES.find(o=>o.id===office)?.actions||[]).filter(a=>a.category===category&&(!q||(a.title+' '+a.effect).toLowerCase().includes(q)));
}
export function mountPolicyDecisions(host,officeId){
 const office=POLICY_OFFICES.find(o=>o.id===officeId);if(!office)throw Error('Unknown office');
 const root=el('section',undefined,'policy-office'),intro=el('aside',undefined,'policy-intro'),nav=el('div',undefined,'policy-tabs'),tools=el('div',undefined,'policy-tools'),search=el('input'),standing=el('select'),panel=el('section');
 intro.append(el('strong','THE POWERS OF '+office.label.toUpperCase()),el('p','Explore the proposed decisions and schemes for this office. These powers are coming soon; no order can be enacted here yet.'));
 nav.setAttribute('role','tablist');nav.setAttribute('aria-label','Decision categories');panel.id='policy-category-panel';panel.setAttribute('role','tabpanel');
 search.type='search';search.placeholder='Search decisions and schemes';search.setAttribute('aria-label',search.placeholder);standing.setAttribute('aria-label','Order status');
 for(const [value,label]of [['catalogue','Planned catalogue'],['active','Active orders'],['history','History']]){const option=el('option',label);option.value=value;standing.append(option);}standing.value='catalogue';
 const dossier=createProgressionDialog(root);let category='economic';const buttons=[];
 function render(){dossier.close();
  for(const {button,id}of buttons){button.setAttribute('aria-selected',String(category===id));button.tabIndex=category===id?0:-1;}
  panel.setAttribute('aria-labelledby','policy-tab-'+category);panel.replaceChildren();
  if(standing.value!=='catalogue'){panel.append(el('p',standing.value==='active'?'Active orders will appear here when these powers become available.':'Decisions and their outcomes will be recorded here when these powers become available.','policy-empty'));return;}
  const rows=policyActions(officeId,category,search.value);
  for(const action of rows){
   const row=el('article',undefined,'policy-row'),art=el('div',undefined,'policy-row-art'),seal=el('img'),body=el('div',undefined,'policy-row-body'),badge=el('span','Coming soon','policy-coming'),button=el('button','Prepare '+action.kind.toLowerCase());
   seal.src='https://www.dunerealms.com/assets/'+office.art;seal.alt='';art.append(seal);body.append(el('small',action.kind),el('h3',action.title),el('p',action.effect));
   const details=el('dl');for(const [label,text]of [['Requirements','Current office and constitutional authority'],['Target','Eligible organisation, world or route'],['Budget','Disclosed before confirmation'],['Duration','Notice, expiry and cooldown to be confirmed']])details.append(el('dt',label),el('dd',text));
   button.type='button';button.disabled=true;button.title='Coming soon — no decision will be enacted';body.append(details,badge,button);row.append(art,body);panel.append(dossier.card(row,{title:action.title,art:seal.src,summary:action.kind+' · Coming soon',channel:'website'}));
  }
  if(!rows.length)panel.append(el('p','No planned actions match your search.','policy-empty'));
 }
 POLICY_CATEGORIES.forEach(([id,label],index)=>{const button=el('button',label);button.type='button';button.id='policy-tab-'+id;button.setAttribute('role','tab');button.setAttribute('aria-controls',panel.id);button.onclick=()=>{category=id;render();};button.onkeydown=e=>{if(!['ArrowLeft','ArrowRight','Home','End'].includes(e.key))return;e.preventDefault();const next=e.key==='Home'?0:e.key==='End'?buttons.length-1:(index+(e.key==='ArrowRight'?1:buttons.length-1))%buttons.length;buttons[next].button.click();buttons[next].button.focus();};buttons.push({button,id});nav.append(button);});
 search.oninput=standing.onchange=render;tools.append(search,standing);root.append(intro,nav,tools,panel);host.replaceChildren(root);render();return()=>{dossier.dispose();root.remove();};
}
