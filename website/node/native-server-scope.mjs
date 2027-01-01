// Native databases remain local. This is a projection, never another ownership store.
const names={caladan:'caladan',kaladam:'caladan',giedi_prime:'giedi-prime',giedermark:'giedi-prime',kaitain:'kaitain',kaiterhof:'kaitain',sigma_draconis_iv:'sigma-draconis-iv',sigmadraken_iv:'sigma-draconis-iv',arrakis:'arrakis',arrakduin:'arrakis'};
export const NATIVE_SERVERS=Object.freeze(['lobby',...new Set(Object.values(names))]);
export function nativeServer(value){return typeof value==='string'?names[value.toLowerCase().replaceAll(' ','_').replaceAll('-','_')]||null:null;}
export function scopeNativeState(state,server){
 if(!NATIVE_SERVERS.includes(server))throw TypeError('Choose a configured native server');
 // Lobby is the existing inspection catalogue, not a shared native game database.
 if(server==='lobby')return {...state,server,relocations:[]};
 const clans=new Map(state.clans.filter(r=>r.lifecycle==='active').map(r=>[r.id,r]));
 const warIds=new Set(),wars=state.wars.filter(w=>{
  const relevant=clans.get(w.attackerId)?.homeServer===server||clans.get(w.defenderId)?.homeServer===server;
  if(relevant&&w.active===true){warIds.add(w.attackerId);warIds.add(w.defenderId);}return relevant;
 });
 const localClans=state.clans.filter(r=>r.lifecycle==='archived'||r.homeServer===server||warIds.has(r.id));
 // Include only a referenced military mother, rather than importing every
 // foreign office or moving a player's original primary clan membership.
 const included=new Set(localClans.map(r=>r.id));
 for(const row of [...localClans])if(row.parent?.kind==='clan'&&!included.has(row.parent.id)){const mother=clans.get(row.parent.id);if(mother?.source?.kind==='military-office-deed'){localClans.push(mother);included.add(mother.id);}}
 const companies=state.companies.filter(r=>r.homeServer===server);
 const needed=new Set(companies.map(r=>r.id)),offices=new Set();
 // A native holding nation needs its parent towns. Only referenced dependencies,
 // never every remote company or political office, are included.
 for(let i=0;i<state.companies.length;i++)for(const r of state.companies)if(needed.has(r.id)&&r.parent){if(r.parent.kind==='company')needed.add(r.parent.id);if(r.parent.kind==='politics')offices.add(r.parent.id);}
 return {...state,server,clans:localClans,companies:state.companies.filter(r=>r.lifecycle==='archived'||needed.has(r.id)),offices:state.offices.filter(r=>r.homeServer===server||offices.has(r.officeKey)),wars,relocations:(state.relocations||[]).filter(r=>r.server===server),...(server==='kaitain'?{imperialAppearance:state.imperialAppearance||null}:{imperialAppearance:undefined})};
}
