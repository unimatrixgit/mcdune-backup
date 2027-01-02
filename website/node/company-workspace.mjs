import {companyEmblemUrl} from '../control-panel/company-emblems.mjs';
import {readCompanyDeed,companyDeedView,companyDeedOperators} from './company-deeds.mjs';
import {identity} from './auth.mjs';
const uuid=/^[a-f0-9]{8}(?:-[a-f0-9]{4}){3}-[a-f0-9]{12}$/i;
export function createCompanyWorkspace(db,{authenticate=request=>identity(request,db)}={}){return async request=>{
 const reply=(data,status=200)=>Response.json(data,{status,headers:{'Cache-Control':'private, no-store',Vary:'Cookie'}});
 if(request.method!=='GET')return reply({message:'Method not allowed.'},405);
 const user=await authenticate(request);if(!user)return reply({message:'Sign in to open Company CP.'},401);
 const params=new URL(request.url).searchParams,id=params.get('company');
 if([...params.keys()].some(k=>k!=='company')||params.getAll('company').length>1||id!==null&&!uuid.test(id))return reply({message:'Choose a valid company.'},400);
 const ownerSource=db.companyDeedsEnabled?'EXISTS(SELECT 1 FROM site_company_deeds d WHERE d.company_id=c.id AND d.owner_account_id=?)':'c.founded_by=?';
 const operators=await companyDeedOperators(db),managedIds=[...operators].filter(([,users])=>users.includes(user.id)).map(([id])=>id);
 const managedClause=managedIds.length?' OR c.id IN ('+managedIds.map(()=>'?').join(',')+')':'';
 const extra=db.companyDeedsEnabled?' OR EXISTS(SELECT 1 FROM site_company_members m WHERE m.company_id=c.id AND m.user_id=?)':'';
 const {results=[]}=await db.prepare('SELECT c.id,c.slug,c.name,c.description,c.status,c.founded_by,c.ceo_account_id,a.username ceo_name,f.username founder_name FROM corrino_companies c LEFT JOIN site_accounts a ON a.id=c.ceo_account_id LEFT JOIN site_accounts f ON f.id=c.founded_by WHERE ('+ownerSource+' OR c.ceo_account_id=?'+extra+managedClause+')'+(db.companyDeedsEnabled?" AND c.status IN ('active','pending')":'')+' ORDER BY c.name LIMIT 100').bind(user.id,user.id,...(db.companyDeedsEnabled?[user.id]:[]),...managedIds).all();
 let companies=results.map(({founded_by,ceo_account_id,...company})=>({...company,role:founded_by===user.id?'Founder':'CEO'}));
 if(db.companyDeedsEnabled)companies=await Promise.all(companies.map(async c=>{const view=companyDeedView(await readCompanyDeed(db,c.id),user.id),requests=view.canManage?(await db.prepare("SELECT a.username FROM site_company_requests r JOIN site_accounts a ON a.id=r.user_id WHERE r.company_id=? AND r.status='pending' ORDER BY r.created_at LIMIT 101").bind(c.id).all()).results:[];const {results:relations}=await db.prepare("SELECT c.id,c.name,c.slug,r.relation_origin,'child' direction FROM site_company_relations r JOIN corrino_companies c ON c.id=r.company_id WHERE r.parent_company_id=? AND c.status='active' UNION ALL SELECT c.id,c.name,c.slug,r.relation_origin,'parent' direction FROM site_company_relations r JOIN corrino_companies c ON c.id=r.parent_company_id WHERE r.company_id=? AND c.status='active' ORDER BY name").bind(c.id,c.id).all();const emblem=await db.prepare('SELECT version,image_blob IS NOT NULL has_emblem FROM site_company_emblems WHERE company_id=?').bind(c.id).first();return{...c,...view,emblem:companyEmblemUrl(c.id,emblem?.version||0),emblemVersion:Number(emblem?.version||0),hasEmblem:!!emblem?.has_emblem,canReview:view.canManage,requests,relations:relations.map(r=>({id:r.id,name:r.name,url:'https://www.dunerealms.com/companies/'+encodeURIComponent(r.slug),emblem:companyEmblemUrl(r.id,0),direction:r.direction,origin:r.relation_origin}))};}));
 if(id&&!companies.some(c=>c.id===id))return reply({message:'This company is not available to your account.'},404);
 return reply({companies,selected:id||companies[0]?.id||null});
};}
