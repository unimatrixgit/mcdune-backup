import {warProvinceGeometry} from './cp-v2-war-province-geometry.mjs';
const el=(tag,text)=>{const n=document.createElement(tag);if(text!==undefined)n.textContent=text;return n;};
const svg=tag=>document.createElementNS('http://www.w3.org/2000/svg',tag);
const artwork={clan:'clan',world:'world',universal:'universal',religious:'universal'};
export function createWarProvinceMap(report,{onProvince=null}={}){
 const root=el('section');root.className='war-province-map';
 const canvas=el('div');canvas.className='war-province-map-canvas';
 const map=svg('svg');map.setAttribute('viewBox','0 0 1000 560');map.setAttribute('role','group');map.setAttribute('aria-label','Campaign Home Block provinces');
 const mode=artwork[report.mode];if(!mode)throw TypeError('Unknown campaign map');
 canvas.style.backgroundImage='url("https://www.dunerealms.com/assets/war-maps/'+mode+'-frontier-v1.png")';
 const geometry=warProvinceGeometry(report.provinceCount),known=new Map(report.provinces.map(p=>[p.slot,p]));
 for(const cell of geometry){
  const province=known.get(cell.slot),path=svg('path');path.setAttribute('d',cell.path);path.setAttribute('class','war-province-cell');
  path.setAttribute('fill',province&&/^#[a-f0-9]{6}$/i.test(province.color)?province.color:'#1b2925');
  if(province){
   const title=svg('title');title.textContent=province.name+' · '+(report.teams.find(t=>t.id===province.ownerSideId)?.name||'Unassigned');path.append(title);
   if(onProvince){path.setAttribute('tabindex','0');path.setAttribute('role','button');path.setAttribute('aria-label',title.textContent);path.addEventListener('click',()=>onProvince(province));path.addEventListener('keydown',e=>{if(e.key==='Enter'||e.key===' '){e.preventDefault();onProvince(province);}});}
  }else path.setAttribute('aria-hidden','true');
  map.append(path);
  if(province){const label=svg('text');label.setAttribute('x',String(cell.x));label.setAttribute('y',String(cell.y));label.setAttribute('class','war-province-number');label.textContent=String(cell.slot+1);map.append(label);}
 }
 canvas.append(map);root.append(canvas);
 const legend=el('div');legend.className='war-province-legend';
 for(const team of report.teams){const row=el('p'),dot=el('span');dot.className='war-province-swatch';if(/^#[a-f0-9]{6}$/i.test(team.color))dot.style.backgroundColor=team.color;row.append(dot,document.createTextNode(team.name+' · '+team.homeBlocks+'/'+team.totalHomeBlocks+' Home Blocks · '+team.progressPercent+'%'));legend.append(row);}
 root.append(legend,el('p','Strategic provinces represent registered Home Blocks. This map does not reveal their world coordinates.'));
 return root;
}
