// Verified read contracts: company-admin, community-admin, quests, kit-market,
// server-control and banking. Every route retains its existing server permission checks.
const array=(data,key)=>{if(!Array.isArray(data?.[key]))throw Error('The service returned an invalid response.');return data[key];};
const text=value=>value==null||value===''?'Unavailable':typeof value==='string'||typeof value==='number'?String(value):(()=>{throw Error('The service returned an invalid record.');})();
export const dateText=value=>{if(value==null)return 'Not recorded';const date=new Date(Number(value));return Number.isFinite(date.getTime())?date.toISOString().replace('T',' ').slice(0,19)+' UTC':'Not recorded';};
const registry='/api/companies/manage?view=registry',events='/api/companies/manage?view=events';
const read=(endpoint,columns,project,extra={})=>({endpoint,columns,project,...extra});
const companies=data=>array(data,'companies');
const companyEvents=data=>array(data,'events');
const bank=data=>{if(!data?.bank||data.bank.currency!=='dunemarks'||typeof data.bank.balanceDunemarks!=='string')throw Error('Treasury data is temporarily unavailable.');return data.bank;};
const definitions=data=>array(data,'definitions');
export const BUREAU_READS=Object.freeze({
 'company-management-v2':[
  read(registry,['Company','Standing','Description','Updated'],data=>companies(data).map(c=>[text(c.name),text(c.status),text(c.description),dateText(c.updated_at)]),{paged:true}),
  read(registry,['Company','Founder','CEO'],data=>companies(data).map(c=>[text(c.name),text(c.founder),c.ceo?text(c.ceo):'Not appointed']),{paged:true}),
  {pending:'Corporate settings are not available through the verified read service. No changes can be submitted.'}
 ],
 'company-audit':[
  read(events,['Company','Action','Recorded by','Recorded at'],data=>companyEvents(data).map(e=>[text(e.company),text(e.action),text(e.actor),dateText(e.created_at)]),{paged:true}),
  read(events,['Company','Change','Recorded at'],data=>companyEvents(data).filter(e=>e.action==='appoint-ceo').map(e=>[text(e.company),'CEO appointment',dateText(e.created_at)]),{paged:true}),
  {pending:'Compliance reports need a verified reporting service. Audit entries do not imply a compliance verdict.'}
 ],
 'website-posts':[
  read('/api/cp/posts',['Title','Category','Standing','Updated'],data=>array(data,'posts').filter(p=>p.status==='draft').map(p=>[text(p.title),text(p.category),text(p.status),dateText(p.updated_at)])),
  {pending:'A publication scheduling service is not available. Drafts and published news are shown in their respective tabs.'},
  read('/api/cp/posts',['Title','Category','Published'],data=>array(data,'posts').filter(p=>p.status==='published').map(p=>[text(p.title),text(p.category),dateText(p.published_at)]))
 ],
 'exchange-admin':[
  read('/api/cp/exchange',['Listing','Seller','Quantity','Price'],data=>{if(data.connected!==true)throw Error('The game exchange is temporarily unavailable.');return array(data,'listings').map(l=>[text(l.material),text(l.seller_name),text(l.quantity),text(l.price)]);}),
  {pending:'Listing moderation is not enabled in this preview. No exchange listing can be changed here.'},
  {pending:'Trade oversight requires a separate authorized history service.'}
 ],
 'server-kits':[
  read('/api/kits/catalogue',['Kit','Seller','Quality','Price (DM)'],data=>{if(data.currency!=='dunemarks')throw Error('Invalid kit currency.');return array(data,'listings').map(l=>{if(!Number.isSafeInteger(l.priceCents)||l.priceCents<0)throw Error('Invalid kit price.');const cents=String(l.priceCents).padStart(3,'0');return [text(l.name),text(l.sellerName),text(l.quality),cents.slice(0,-2)+'.'+cents.slice(-2)];});}),
  {pending:'Kit administration requires a separately validated editing workflow. The catalogue is read-only.'},
  {pending:'Network-wide delivery reconciliation needs a staff-scoped delivery service. Personal receipts are not a network delivery register.'}
 ],
 'quests-admin':[
  read('/api/quests/admin',['Campaign','Standing','Engine'],data=>definitions(data).map(q=>[text(q.title),q.enabled?'Enabled':'Paused',text(q.engine)])),
  read('/api/quests/admin',['Campaign','Version','Description'],data=>definitions(data).map(q=>[text(q.title),text(q.version),text(q.description)])),
  read('/api/quests/admin',['Campaign','State','Server','Assigned'],data=>array(data,'events').map(e=>[text(e.title),text(e.status),text(e.serverId),dateText(e.assignedAt)]))
 ],
 'server-operations':[
  read('/api/servers',['Server','State','Detail'],data=>array(data,'servers').map(s=>[text(s.name),text(s.state),text(s.detail)])),
  {pending:'Power and console actions are disabled in this preview. Viewing status never starts, stops or restarts a server.'},
  {pending:'An authorized incident register is not connected.'}
 ],
 'staff-bank':[
  read('/api/bank/staff',['Treasury','Balance (DM)','Account'],data=>{const b=bank(data);return [['Imperial Revenue',b.balanceDunemarks,text(b.accountNumber)]];}),
  read('/api/bank/staff',['Action','Amount (DM)','Balance (DM)','Recorded'],data=>array(bank(data),'ledger').map(l=>[text(l.action),text(l.amountDunemarks),text(l.balanceDunemarks),dateText(l.createdAt)])),
  {pending:'Treasury allocations are not enabled in this read-only preview.'}
 ],
 'forum-admin':[
  read('/api/cp/forum/reports',['Report','Content type','Reason','Reported'],data=>array(data,'reports').map(r=>[text(r.id),text(r.target_type),text(r.reason),dateText(r.created_at)])),
  {pending:'Moderation actions are not enabled in this read-only preview.'},
  {pending:'Community policy editing is not connected.'}
 ],
 // Existing native ticket desks are the authority. Retired /api/cp/tickets
 // endpoints and GET endpoints that issue rewards are intentionally never called.
 'staff-tickets':[
  read('/api/overview/staff',['Queue','Open cases','Availability'],data=>array(data,'metrics').filter(m=>['open-support','open-appeals'].includes(m.key)).map(m=>[text(m.label),m.available?text(m.value):'Unavailable',m.available?'Available':'Temporarily unavailable'])),
  {pending:'Staff assignments remain in the existing support desk until a scoped assignment API is verified.'},
  {pending:'Resolution history needs an authorized case-history service.'}
 ]
});
