import {PUBLIC_OFFICES} from './public-government.mjs';
import {passiveOrderRecords} from './political-passive-orders.mjs';
import {currentNaib} from './naib-membership.mjs';
import {readOrganisationNetwork} from './organisation-network.mjs';
const site='https://www.dunerealms.com',cp='https://cp.dunerealms.com';
// Public membership is separate from ownership holdings and never grants rights.
export async function readMemberAffiliations(db,target,{clan=null,politicalOffices=[],politicalAppointments=[]}={}){
 const records=new Map(),add=record=>records.set(record.type+':'+record.id,record);
 if(clan)add({id:clan.id,name:clan.name,type:'Clan',entityKind:'clan',url:site+'/clans/'+encodeURIComponent(clan.tag),emblem:cp+'/api/clan-emblems/'+encodeURIComponent(clan.id)});
 if(db.companyDeedsEnabled){
  const {results}=await db.prepare("SELECT DISTINCT c.id,c.name,c.slug FROM corrino_companies c LEFT JOIN site_company_deeds d ON d.company_id=c.id WHERE c.status='active' AND (d.owner_account_id=? OR c.ceo_account_id=? OR EXISTS(SELECT 1 FROM site_company_members m WHERE m.company_id=c.id AND m.user_id=?)) ORDER BY c.name,c.id").bind(target.id,target.id,target.id).all();
  for(const row of results)add({id:row.id,name:row.name,type:'Company',entityKind:'company',url:site+'/companies/'+encodeURIComponent(row.slug),emblem:cp+'/api/company-emblems/'+encodeURIComponent(row.id)});
 }
 const offices=new Set([...politicalOffices.map(o=>o.key),...politicalAppointments.map(a=>a.office_key)]);
 if(db.naibCouncilEnabled&&await currentNaib(db,target.id))offices.add('arrakis');
 for(const key of offices){const office=PUBLIC_OFFICES.find(o=>o.key===key);if(office)add({id:key,name:office.scope,type:'Political office',entityKind:'politics',url:site+'/political-houses/'+encodeURIComponent(key),emblem:site+'/assets/seals/'+office.art});}
 for(const order of await passiveOrderRecords(db,{actor:target}))if(order.membership)add({id:order.id,name:order.name,type:'Political order',entityKind:'politics',url:site+'/political-houses/'+order.id,emblem:order.emblem});
 return {state:'available',records:[...records.values()]};
}
export async function readMemberAffiliationNetwork(db,target,affiliations,{clock=Date.now,readNetwork=readOrganisationNetwork}={}){
 const own=await readNetwork(db,{ownerId:target.id,clock}),nodes=new Map(own.network.nodes.map(n=>[n.id,n])),edges=new Map(),owners=new Set([own.ownerId]);
 const addEdge=edge=>edges.set(edge.from+'>'+edge.to,edge),person='person:'+target.username;
 for(const edge of own.network.edges)addEdge(edge);
 for(const record of affiliations.records){
  const kind=record.entityKind,nodeId=(kind==='politics'?'office':kind)+':'+record.id;
  if(['clan','company'].includes(kind)&&!nodes.has(nodeId)){
   const linked=await readNetwork(db,{kind,id:record.id,clock});owners.add(linked.ownerId);
   for(const node of linked.network.nodes)nodes.set(node.id,node);
   for(const edge of linked.network.edges)addEdge(edge);
  }
  if(!nodes.has(nodeId))nodes.set(nodeId,{id:nodeId,kind:kind==='politics'?'office':kind,name:record.name,url:record.url,image:record.emblem});
  if(!edges.has(person+'>'+nodeId))addEdge({from:person,to:nodeId,kind:'membership'});
 }
 const network={state:'available',...own.network,nodes:[...nodes.values()],edges:[...edges.values()],positions:owners.size===1?own.network.positions:{},readOnly:owners.size>1};
 // A combined membership view must not let the layout editor replace it with
 // another owner's editable projection. Existing ownership APIs stay unchanged.
 if(owners.size===1){const source=network.nodes.find(n=>['clan','company'].includes(n.kind));if(source)network.source={kind:source.kind,id:source.id.split(':').slice(1).join(':')};}
 return network;
}
