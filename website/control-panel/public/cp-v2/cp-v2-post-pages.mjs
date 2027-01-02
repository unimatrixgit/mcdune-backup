import {createCPV2Page,element as el} from './cp-v2-page-template.mjs';
import {mountNativeService} from './cp-v2-native-services.mjs';
import {mountDesignPage} from './cp-v2-design-pages.mjs';
export const POST_IMPORTS=Object.freeze({
 'company-inbox':{service:'post-mail',title:'Company mail',folder:'INBOX',initialTab:'company-inbox'},
 'clan-inbox':{service:'post-mail',title:'Clan / Company mail',folder:'INBOX',initialTab:'clan-inbox'},
 'faction-inbox':{service:'post-mail',title:'House Inbox',folder:'INBOX',initialTab:'faction-inbox'},
 'imperial-inbox':{service:'post-mail',title:'Office mail',folder:'INBOX',initialTab:'imperial-inbox'},
 'staff-inbox':{service:'post-mail',title:'Staff Inbox',folder:'INBOX',initialTab:'staff-inbox'},
 'mail-inbox':{service:'post-mail',title:'Incoming Dispatches',folder:'INBOX'},
 'shared-inbox':{service:'post-mail',title:'Incoming Dispatches',folder:'INBOX'},
 'mail-compose':{service:'post-mail',title:'Compose Dispatch',folder:'INBOX',composeMessage:true},
 'mail-sent':{service:'post-mail',title:'Sent Dispatches',folder:'Sent'},
 'mail-drafts':{service:'post-mail',title:'Draft Dispatches',folder:'Drafts'},
 'mail-archive':{service:'post-mail',title:'Imperial Archives',folder:'Archive'},
 'mail-trash':{service:'post-mail',title:'Discarded Dispatches',folder:'Trash'},
 'mail-settings':{service:'post-settings',title:'Correspondence Settings'},
 webmail:{service:'post-webmail',title:'DuneRealms Mail'}
});
function mountPostPageContent(host,id,{fetcher=fetch,initialTab,title}={}){
 if(id==='mail-request'){
 const box=el('section',undefined,'cp-v2-personal-box');box.append(el('h4','Request an inbox'),el('p','PLANNED · This request does not create a ticket or mailbox yet.'));
 const form=el('form'),fields=el('fieldset');for(const [label,type]of [['Requested inbox name','text'],['Purpose and team','textarea'],['People who need access','textarea']]){const wrap=el('label',label),input=el(type==='textarea'?'textarea':'input');if(type!=='textarea')input.type=type;wrap.append(input);fields.append(wrap);}const confirm=el('label',' I have reviewed this proposed inbox request.'),check=el('input');check.type='checkbox';confirm.prepend(check);const submit=el('button','Support request workflow · not connected');submit.type='button';submit.disabled=true;fields.append(confirm,submit);form.append(fields);form.onsubmit=event=>event.preventDefault();box.append(form,el('p','Planned workflow: submit a Support ticket → review and create the mailbox → close the completed ticket → add the authorised inbox to this menu. No step runs automatically in this placeholder.'));
 const {root}=createCPV2Page({shellHost:host,title:'Request inbox',description:'A place to request a new email inbox through Support.',artwork:'nav-support-v2.webp',tabs:[{id:'request-inbox',label:'Inbox request',content:box}]});host.replaceChildren(root);return()=>root.remove();
 }
 const page=POST_IMPORTS[id];
 if(page)return mountNativeService(host,page.service,{fetcher,singleHeading:true,folder:page.folder,composeMessage:page.composeMessage,title:title||page.title,initialTab:page.initialTab||initialTab});
 // The current API has no saved address book or mailbox administration service.
 // Retain the authored, explicitly labelled design placeholders for those features.
 if(['mail-contacts','mail-admin'].includes(id))return mountDesignPage(host,'post/'+id);
 throw Error('Unknown Imperial Post page.');
}

export function mountPostPage(host,id,options={}){const dispose=mountPostPageContent(host,id,options);if(POST_IMPORTS[id]?.service==='post-mail')return dispose;const footer=el('footer',undefined,'pb-group-footer'),link=el('a');link.href='https://www.dunerealms.com/corrino-group.html';const logo=el('img');logo.src='https://www.dunerealms.com/assets/spost-logo-v1.svg';logo.alt='Spost';logo.width=130;logo.height=43;link.append(el('span','Service provided by Spost — part of Corrino Group'),logo);footer.append(link);host.append(footer);return()=>{if(typeof dispose==='function')dispose();footer.remove();};}
