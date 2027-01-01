import {element as el} from './cp-v2-page-template.mjs';
export const ECONOMY_SERIES=[['circulatingMinor','Money supply','#e8c86c','DM'],['priceIndexMicros','System prices','#efaa49','index'],['savingsBps','Savings rate','#a5dfc9','rate'],['loanBps','Loan rate','#d98aa5','rate'],['payIndexMicros','Staff pay index','#85bde5','index']];
export function normalisedEconomicSeries(records,field){
 const valid=v=>Number.isSafeInteger(v)&&v>=0,first=records.find(r=>valid(r[field]));
 if(!first||first[field]===0)return [];
 return records.map((r,i)=>valid(r[field])?{i,value:r[field]/first[field]*100}:null);
}
const actual=(v,unit)=>v==null?'Not recorded':unit==='DM'?(v/100).toLocaleString('en-GB',{minimumFractionDigits:2,maximumFractionDigits:2})+' DM':unit==='rate'?(v/100).toFixed(2)+'% p.a.':(v/1000000).toFixed(3)+'×';
const date=t=>new Date(t).toLocaleString('en-GB',{timeZone:'Europe/Brussels',dateStyle:'medium',timeStyle:'short'});
const svgEl=(tag,attrs={})=>{const n=document.createElementNS('http://www.w3.org/2000/svg',tag);for(const [k,v]of Object.entries(attrs))n.setAttribute(k,String(v));return n;};
export function mountEconomyChart(host,{fetcher=fetch}={}){
 if(!document.querySelector('link[data-economy-chart]')){const css=el('link');css.rel='stylesheet';css.href=new URL('./cp-v2-economy-chart.css',import.meta.url).href;css.dataset.economyChart='';document.head.append(css);}
 const root=el('section',undefined,'pb-economy-chart'),header=el('header'),periods=el('nav'),legend=el('div',undefined,'pb-economy-legend'),message=el('p'),plot=el('div'),selection=el('label'),selector=el('select'),details=el('dl',undefined,'pb-economy-values');
 periods.setAttribute('aria-label','Economic observation period');message.setAttribute('role','status');selection.append(el('span','Observation'),selector);selector.setAttribute('aria-label','Select economic observation');
 header.append(el('h3','Economic trends'),periods);root.append(header,legend,message,plot,selection,details,el('p','Lines start at index 100 for comparison. Select an observation for actual values. Missing or zero-baseline series are not plotted.','pb-muted'));host.append(root);
 let active=true,period='30D',records=[],selected=0,request=null;const visible=new Set(ECONOMY_SERIES.map(s=>s[0]));
 function showDetails(){details.replaceChildren();const r=records[selected];if(!r)return;for(const [field,label,,unit]of ECONOMY_SERIES)details.append(el('dt',label),el('dd',actual(r[field],unit)));details.append(el('dt','Snapshot'),el('dd',r.id));}
 function draw(){plot.replaceChildren();if(!records.length)return;
  const sets=ECONOMY_SERIES.filter(s=>visible.has(s[0])).map(s=>({s,points:normalisedEconomicSeries(records,s[0])})),values=sets.flatMap(s=>s.points.filter(Boolean).map(p=>p.value));
  if(!values.length){plot.append(el('p','No selected series has a positive baseline. Recorded values remain available below.'));return;}
  const lo=Math.min(90,...values),hi=Math.max(110,...values),x=i=>60+i/Math.max(1,records.length-1)*800,y=v=>240-(v-lo)/(hi-lo)*210,svg=svgEl('svg',{viewBox:'0 0 900 290',role:'img','aria-label':'Economic line graph; each series starts at index 100'});
  for(let i=0;i<=4;i++){const v=lo+(hi-lo)*i/4;svg.append(svgEl('line',{x1:60,x2:860,y1:y(v),y2:y(v),stroke:'#61745c','stroke-opacity':'.4'}));const t=svgEl('text',{x:50,y:y(v)+4,'text-anchor':'end',fill:'#dedcc7','font-size':12});t.textContent=v.toFixed(0);svg.append(t);}
  for(const {s,points}of sets){let d='';for(const p of points){if(!p)continue;d+=(points[p.i-1]?'L':'M')+x(p.i)+','+y(p.value)+' ';}svg.append(svgEl('path',{d,fill:'none',stroke:s[2],'stroke-width':2.5}));for(const p of points.filter(Boolean))svg.append(svgEl('circle',{cx:x(p.i),cy:y(p.value),r:p.i===selected?4:2,fill:s[2]}));}
  svg.append(svgEl('line',{x1:x(selected),x2:x(selected),y1:20,y2:245,stroke:'#efe3ba','stroke-dasharray':'4 4'}));
  for(const i of [...new Set([0,Math.floor((records.length-1)/2),records.length-1])]){const t=svgEl('text',{x:x(i),y:273,'text-anchor':'middle',fill:'#dedcc7','font-size':12});t.textContent=new Date(records[i].observedAt).toLocaleDateString('en-GB',{timeZone:'Europe/Brussels',day:'2-digit',month:'short'});svg.append(t);}plot.append(svg);
 }
 for(const [field,label,color]of ECONOMY_SERIES){const b=el('button',label);b.type='button';b.style.borderColor=color;b.setAttribute('aria-pressed','true');b.onclick=()=>{visible.has(field)?visible.delete(field):visible.add(field);b.setAttribute('aria-pressed',String(visible.has(field)));draw();};legend.append(b);}
 for(const value of ['7D','30D','90D','1Y']){const b=el('button',value);b.type='button';b.dataset.period=value;b.onclick=()=>{period=value;void load();};periods.append(b);}
 selector.onchange=()=>{selected=Number(selector.value);draw();showDetails();};
 async function load(){request?.abort();const abort=new AbortController();request=abort;message.hidden=false;message.textContent='Loading sealed economic observations…';for(const b of periods.children)b.setAttribute('aria-pressed',String(b.dataset.period===period));
  try{const response=await fetcher('/api/bank/public/economy?period='+period,{credentials:'omit',signal:AbortSignal.any([abort.signal,AbortSignal.timeout(15000)])}),data=await response.json();if(!response.ok)throw Error(data.message||'Economic observations unavailable.');if(!active||abort.signal.aborted)return;
   records=data.records||[];selected=Math.max(0,records.length-1);selector.replaceChildren(...records.map((r,i)=>{const o=el('option',date(r.observedAt));o.value=String(i);return o;}));selector.value=String(selected);selection.hidden=!records.length;message.hidden=!!records.length;message.textContent=data.message||'Economic history begins after the new budget and first sealed observation. No historical data has been invented.';draw();showDetails();
  }catch(e){if(active&&!abort.signal.aborted){records=[];plot.replaceChildren();details.replaceChildren();selection.hidden=true;message.textContent=e.message;}}
 }
 void load();return()=>{active=false;request?.abort();root.remove();};
}
