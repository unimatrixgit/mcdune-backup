export function filterClanDirectory(clans,{query='',world='',kind='',sort='name'}={}){
 const q=query.trim().toLowerCase();return clans.filter(c=>(!q||[c.name,c.tag,c.description,c.realm,c.homeworldName,c.owner_username,c.owner_name].some(v=>String(v||'').toLowerCase().includes(q)))&&(!world||c.home_world===world)&&(!kind||(kind==='institution'?!!c.institution_key:!c.institution_key))).slice().sort((a,b)=>sort==='members'?Number(b.member_count)-Number(a.member_count)||a.name.localeCompare(b.name):a.name.localeCompare(b.name));
}
