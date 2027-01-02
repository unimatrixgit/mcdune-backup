import {readFileSync} from 'node:fs';
export const RELEASE=Object.freeze(JSON.parse(readFileSync(new URL('../web/release.json',import.meta.url),'utf8')));
if(!['alpha','beta'].includes(RELEASE.stage)||!/^\d+(?:\.\d+){3}$/.test(RELEASE.version))throw Error('Invalid public release version');
export const RELEASE_VERSION=RELEASE.version;
export const RELEASE_LABEL=(RELEASE.stage==='beta'?'Open Beta':'Alpha')+' '+RELEASE.version;
export function applyReleaseLabels(html){
 return html.replace(/(<span\b[^>]*\bdata-release-label[^>]*>)[^<]*(<\/span>)/g,(_,open,close)=>open+RELEASE_LABEL+close);
}
export const RELEASE_CSS=`\n.dune-release-badge{display:block;width:max-content;max-width:100%;margin:5px auto 0;padding:4px 12px;border:1px solid #ba9952;border-radius:20px;background:linear-gradient(120deg,#102d25,#263c2a);color:#ead190;font:600 11px/1.4 system-ui,sans-serif;letter-spacing:.09em;text-align:center;white-space:nowrap;box-shadow:0 2px 8px #0003}.dune-release-badge::before{content:'✦';margin-right:6px;color:#cda64f}\n`;
export async function updateReleaseBadge(badge,releaseApi,fallback,fetcher=fetch){
 const label=(stage,version)=>{
  if(!['alpha','beta'].includes(stage)||typeof version!=='string'||!/^\d+(?:\.\d+){3}$/.test(version))throw Error('Invalid release branding');
  return (stage==='beta'?'Open Beta':'Alpha')+' '+version;
 };
 const read=async url=>{
  const response=await fetcher(url,{cache:'no-store'});
  if(!response.ok)throw Error('Release branding unavailable');
  return response.json();
 };
 badge.textContent=label(fallback.stage,fallback.version);
 try{
  const release=await read(releaseApi);
  badge.textContent=label(release.stage,release.releaseVersion);
 }catch{
  try{
   const release=await read('/release.json');
   badge.textContent=label(release.stage,release.version);
  }catch{/* Keep the built release label. */}
 }
}

export const RELEASE_SCRIPT=`\n(()=>{
 const update=${updateReleaseBadge.toString()};
 const stamp=()=>{
  const brand=document.querySelector('.dune-site-header .wordmark');
  if(!brand)return false;
  if(!brand.querySelector('.dune-release-badge')){
   const badge=document.createElement('span');
   badge.className='dune-release-badge';
   brand.append(badge);
   const api=location.hostname==='cp.dunerealms.com'?'/api/menu-badges':'https://cp.dunerealms.com/api/menu-badges';
   update(badge,api,${JSON.stringify({stage:RELEASE.stage,version:RELEASE.version})});
  }
  return true;
 };
 if(!stamp()){
  const observer=new MutationObserver(()=>{if(stamp())observer.disconnect();});
  observer.observe(document.documentElement,{childList:true,subtree:true});
 }
})();\n`;
