// Read adapters for existing authorised services. No payment or membership writes.
export function projectClanTreasury(view,clanId,{kind='clan'}={}){
 const entity=Array.isArray(view?.entities)?view.entities.find(e=>e.kind===kind&&e[kind==='company'?'companyId':'clanId']===clanId):null;
 if(!entity)throw Error('Clan bank access unavailable');
 const accounts=(entity.accounts||[]).filter(a=>a.state==='active'&&a.type==='105').map(a=>{
  if(typeof a.id!=='string'||!a.id||!/^DR\d{14}$/.test(a.number||'')||typeof a.available!=='string'||!/^-?\d+\.\d{2}$/.test(a.available))throw Error('Clan funds were not confirmed');
  return {id:a.id,number:a.number,available:a.available};
 });return {state:entity.state,accounts};
}
async function read(fetcher,path,body){const response=await fetcher(path,{method:body?'POST':'GET',credentials:'same-origin',cache:'no-store',signal:AbortSignal.timeout(10000),...(body?{headers:{'Content-Type':'application/json'},body:JSON.stringify(body)}:{})});if(!response.ok)throw Error('Service unavailable');return response.json();}
export async function loadClanTreasury(clanId,{fetcher=fetch}={}){return projectClanTreasury(await read(fetcher,'/api/bank/overview'),clanId);}
export async function loadClanMail({fetcher=fetch,clanId}={}){const result=await read(fetcher,'/api/internal-mail/messages/list',{scope:'clan',...(clanId?{clanId}:{}),folder:'INBOX',offset:0,limit:1,unread:true});if(!Number.isSafeInteger(result.total)||result.total<0)throw Error('Unread count unavailable');return result.total;}

export async function loadClanClaims(clanId,{fetcher=fetch}={}){return (await read(fetcher,'/api/v1/claims/overview?clanId='+encodeURIComponent(clanId))).claims;}

export async function loadCompanyTreasury(companyId,{fetcher=fetch}={}){return projectClanTreasury(await read(fetcher,'/api/bank/overview'),companyId,{kind:'company'});}

export async function loadCompanyClaims(companyId,{fetcher=fetch}={}){return (await read(fetcher,'/api/v1/company-claims/overview?companyId='+encodeURIComponent(companyId))).claims;}

export function projectOfficeTreasury(view,bankEntityId){
 if(typeof bankEntityId!=='string'||!bankEntityId)throw Error('Office bank access unavailable');
 const entity=Array.isArray(view?.entities)?view.entities.find(e=>e.id===bankEntityId&&e.kind==='office'):null;
 if(!entity)throw Error('Office bank access unavailable');
 const accounts=(entity.accounts||[]).filter(a=>a.state==='active'&&a.type==='107').map(a=>{if(typeof a.id!=='string'||!a.id||!/^DR\d{14}$/.test(a.number||'')||typeof a.available!=='string'||! /^-?\d+\.\d{2}$/.test(a.available))throw Error('Office funds were not confirmed');return{id:a.id,number:a.number,available:a.available};});return{state:entity.state,accounts};
}
export async function loadOfficeTreasury(bankEntityId,{fetcher=fetch}={}){return projectOfficeTreasury(await read(fetcher,'/api/bank/overview'),bankEntityId);}

export async function loadProtectedClaims(protectedId,{fetcher=fetch}={}){return(await read(fetcher,'/api/v1/protected-claims/overview?protectedId='+encodeURIComponent(protectedId))).claims;}
