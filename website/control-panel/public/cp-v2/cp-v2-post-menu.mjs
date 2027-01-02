const item=(id,label,artwork)=>({id,label,artwork,viewPermission:'web.mail.internal.view',managePermission:'web.mail.internal.view'});
export function mailboxMenu(data){
 if(!data||data.eligible!==true)throw Error('Internal mailbox access could not be confirmed.');
 const rows=[item('mail-inbox','Inbox','mail-stamp-personal.svg')];
 if(typeof data.clan?.name==='string'&&data.clan.name.trim())rows.push(item('clan-inbox','Clan / Company','mail-stamp-clan.svg'));
 if(data.company?.name&&(!data.clan?.name||!data.company.sharedWithClan))rows.push(item('company-inbox',data.company.separate?'Company mail':'Clan / Company','mail-stamp-clan.svg'));
 if(typeof data.faction?.name==='string'&&data.faction.name.trim())rows.push(item('faction-inbox',data.faction.name,'mail-stamp-faction.svg'));
 if(data.imperial===true)rows.push(item('imperial-inbox','Office mail','mail-stamp-imperial.svg'));
 if(data.staff===true)rows.push(item('staff-inbox','Staff','mail-stamp-staff.svg'));
 rows.push(item('mail-request','Request inbox','mail-stamp-personal.svg'));
 return rows;
}
export async function loadMailboxMenu({fetcher=fetch}={}){
 const response=await fetcher('/api/internal-mail/me',{credentials:'same-origin',cache:'no-store',signal:AbortSignal.timeout(20000)}),data=await response.json();
 if(!response.ok)throw Error(data.message||'Your inbox directory could not be loaded.');
 return mailboxMenu(data);
}
