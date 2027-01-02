import {createCPV2Page,element as el} from './cp-v2-page-template.mjs';
import {renderNewsBody,validateNewsContent,newsLink,newsImage} from '../news-format.mjs';
const uuid=/^[a-f0-9]{8}(?:-[a-f0-9]{4}){3}-[a-f0-9]{12}$/i;
const states=['draft','published','archived'];
export function newsroomRights(user){const p=new Set(user?.permissions||[]);return {view:p.has('web.menu.posts')&&p.has('web.posts.view'),edit:p.has('web.menu.posts')&&p.has('web.posts.edit'),publish:p.has('web.posts.publish')};}
export function validateNewsroom(data){
 if(!data||!Array.isArray(data.posts)||data.posts.length>200||!Array.isArray(data.categories)||data.categories.length>100)throw Error('Invalid news register response.');
 for(const p of data.posts)if(!p||!uuid.test(p.id||'')||typeof p.title!=='string'||typeof p.body!=='string'||typeof p.category!=='string'||!states.includes(p.status)||!Number.isSafeInteger(Number(p.version))||Number(p.version)<1)throw Error('Invalid article record.');
 for(const c of data.categories)if(typeof c.category_key!=='string'||typeof c.label!=='string')throw Error('Invalid news categories.');
 return data;
}
export function newsPayload(input,previous,categories,rights){
 if(!rights.edit)throw Error('News editing permission is required.');
 const title=String(input.title||'').trim(),body=String(input.body||'').trim(),category=input.category,status=input.status;
 if(title.length<5||title.length>120||body.length<10||body.length>12000||!states.includes(status)||!categories.some(c=>c.category_key===category))throw Error('Choose a category, a title of 5–120 characters and content of 10–12,000 characters.');
 if((status!=='draft'||previous&&previous.status!=='draft')&&!rights.publish)throw Error('Publishing permission is required to change published or archived posts.');
 if(previous&&(!uuid.test(previous.id||'')||!Number.isSafeInteger(Number(previous.version))))throw Error('Refresh the article before saving.');
 return {title,body:validateNewsContent(body),category,status,...(previous?{id:previous.id,version:Number(previous.version)}:{})};
}
const time=value=>{const d=new Date(Number(value));return value&&Number.isFinite(d.getTime())?d.toLocaleString('en-GB'):'Not recorded';};
function articlePreview(host,title,body){
 const content=el('div',undefined,'article-body');content.innerHTML=renderNewsBody(body);for(const style of content.querySelectorAll('link'))style.remove();host.replaceChildren(el('h3',title||'Untitled article'),content);
}
export function mountNewsroom(host,{fetcher=fetch}={}){
 let active=true,posts=[],categories=[],rights={view:false,edit:false,publish:false},current=null,busy=false,uncertain=false,readGeneration=0,readController=null,registerPage=1,archivePage=1;
 const pending=new Set(),rootBox=el('div',undefined,'cp-v2-newsroom');
 const notice=el('p','Checking newsroom access…','cp-v2-news-status');notice.setAttribute('role','status');notice.setAttribute('aria-live','polite');
 const register=el('section',undefined,'cp-v2-company-section'),editor=el('section',undefined,'cp-v2-company-section'),archive=el('section',undefined,'cp-v2-company-section');
 const search=el('input');search.type='search';search.placeholder='Search titles, categories and article text';search.setAttribute('aria-label','Search news posts');
 const filter=el('select');filter.setAttribute('aria-label','Filter publication status');for(const [value,label]of [['all','All posts'],['draft','Drafts'],['published','Published'],['archived','Archived']]){const o=el('option',label);o.value=value;filter.append(o);}
 const refresh=el('button','Refresh register'),create=el('button','New article');refresh.type=create.type='button';create.disabled=true;
 const sort=el('select');sort.setAttribute('aria-label','Sort news articles');for(const [value,label]of [['updated','Recently updated'],['title','Article title'],['status','Publication status']]){const option=el('option',label);option.value=value;sort.append(option);}
 const toolbar=el('div',undefined,'cp-v2-company-actions');toolbar.append(search,filter,sort,refresh,create);const count=el('p'),list=el('div',undefined,'cp-v2-news-list');register.append(toolbar,count,list);
 const editorTitle=el('h4','Write an article'),form=el('form');form.className='cp-v2-news-form';const fields={};
 function field(label,name,tag='input'){const wrap=el('label',label),input=el(tag);input.name=name;input.setAttribute('aria-label',label);wrap.append(input);form.append(wrap);fields[name]=input;return input;}
 const title=field('Article title','title');title.required=true;title.minLength=5;title.maxLength=120;
 const category=field('News category','category','select');category.required=true;
 const body=field('Article content','body','textarea');body.required=true;body.minLength=10;body.maxLength=12000;body.rows=14;body.placeholder='Write paragraphs, # headings and - list items.';
 const formatting=el('div',undefined,'cp-v2-company-actions');formatting.setAttribute('role','group');formatting.setAttribute('aria-label','Article formatting');
 function insert(before,after='',fallback='text',lines=false,literal=false){let start=body.selectionStart,end=body.selectionEnd;if(lines){start=body.value.lastIndexOf('\n',start-1)+1;const next=body.value.indexOf('\n',end);end=next<0?body.value.length:next;}const selected=body.value.slice(start,end)||fallback;const value=literal?before:lines?selected.split('\n').map((line,i)=>(before==='1. '?String(i+1)+'. ':before)+line).join('\n'):before+selected+after;if(body.value.length-(end-start)+value.length>12000){mark('Article content cannot exceed 12,000 characters.');return;}body.setRangeText(value,start,end,'select');body.focus();previewNow();}
 for(const [label,before,after,fallback,lines]of [['Bold','**','**','bold text'],['Italic','*','*','italic text'],['Code','`','`','code'],['Heading','# ','','Heading',true],['Bullet list','- ','','List item',true],['Numbered list','1. ','','List item',true]]){const button=el('button',label);button.type='button';button.onclick=()=>insert(before,after,fallback,lines);formatting.append(button);}body.parentElement.before(formatting);
 const media=el('details');media.append(el('summary','Insert a link or image'));const mediaLabel=el('label','Link label / image alt text'),mediaText=el('input'),addressLabel=el('label','HTTPS address'),address=el('input');mediaText.maxLength=200;address.type='url';address.placeholder='https://www.dunerealms.com/assets/…';mediaLabel.append(mediaText);addressLabel.append(address);media.append(mediaLabel,addressLabel);
 for(const [label,image]of [['Insert link',false],['Insert image',true]]){const button=el('button',label);button.type='button';button.onclick=()=>{const text=mediaText.value.trim(),url=(image?newsImage:newsLink)(address.value.trim());if(!text||/[\[\]\r\n]/.test(text)||!url){mark(image?'Choose a DuneRealms asset image and describe it with alt text.':'Enter a label and a valid HTTPS address.');return;}insert((image?'\n\n!':'')+'['+text+']('+url+')'+(image?'\n\n':''),'','',false,true);};media.append(button);}form.append(media,el('p','Use the controls or Markdown. Images must come from DuneRealms assets and include alt text. Save as Draft to keep your article without publishing.','cp-v2-news-help'));
 const state=field('Publication status','status','select');for(const value of states){const option=el('option',value[0].toUpperCase()+value.slice(1));option.value=value;state.append(option);}
 const consent=el('input');consent.type='checkbox';const consentLabel=el('label',' I confirm the selected publication or archive action.');consentLabel.className='cp-v2-news-confirm';consentLabel.prepend(consent);form.append(consentLabel);
 const save=el('button','Save article');save.type='submit';const clear=el('button','New draft');clear.type='button';const actions=el('div',undefined,'cp-v2-company-actions');actions.append(save,clear);form.append(actions);
 const recovery=el('div');recovery.hidden=true;recovery.append(el('p','The result of the last write is uncertain. Check the register before attempting another write.'));
 const checked=el('input');checked.type='checkbox';const checkedLabel=el('label',' I checked the register and understand that another submission may create a duplicate.');checkedLabel.prepend(checked);const resume=el('button','Return to editing');resume.type='button';resume.disabled=true;checked.onchange=()=>resume.disabled=!checked.checked;resume.onclick=()=>{uncertain=false;recovery.hidden=true;updateControls();};recovery.append(checkedLabel,resume);
 const preview=el('details'),previewBody=el('article');preview.append(el('summary','Preview article'),previewBody);form.append(preview);editor.append(editorTitle,form,recovery);
 archive.append(el('h4','Published articles and archive'),el('p','Published articles can be viewed on the public website. Archived articles remain editable by authorised publishers.'));const archiveList=el('div',undefined,'cp-v2-news-list');archive.append(archiveList);
 const {root,activate}=createCPV2Page({title:'Imperial Newsroom',description:'Create, edit, publish and archive DuneRealms news using the existing news service.',artwork:'nav-manual-v2.webp',tabs:[{id:'news-register',label:'News register',content:register},{id:'news-editor',label:'Write & edit',content:editor},{id:'news-archive',label:'Published & archive',content:archive}]});
 rootBox.append(notice,root);host.replaceChildren(rootBox);
 function mark(message){if(active)notice.textContent=message;}
 function updateControls(){
  for(const n of form.querySelectorAll('input,textarea,select,button'))n.disabled=busy||uncertain||!rights.edit;
  for(const option of state.options)option.disabled=option.value!=='draft'&&!rights.publish;
  if(current&&current.status!=='draft'&&!rights.publish)for(const n of form.querySelectorAll('input,textarea,select,button'))n.disabled=true;
  create.disabled=busy||uncertain||!rights.edit;refresh.disabled=busy;search.disabled=!rights.view;filter.disabled=sort.disabled=!rights.view;
  consentLabel.hidden=state.value==='draft'&&(!current||current.status==='draft');
  if(!consentLabel.hidden&&!consent.checked)save.disabled=true;
  for(const n of rootBox.querySelectorAll('[data-news-mutation]'))n.disabled=busy||uncertain||!rights.edit;
 }
 function previewNow(){articlePreview(previewBody,title.value,body.value);updateControls();}
 function selectPost(post){if(busy||uncertain)return;if((title.value||body.value)&&!sameEditor(post)&&!window.confirm('Replace the current editor contents? Unsaved text will be lost.'))return;current=post;title.value=post?.title||'';body.value=post?.body||'';category.value=post?.category||categories[0]?.category_key||'';state.value=post?.status||'draft';consent.checked=false;editorTitle.textContent=post?'Editing: '+post.title:'Write an article';previewNow();activate('news-editor');title.focus();mark(post?'Editing revision '+post.version+'.':'New draft.');}
 function sameEditor(post){return current?.id===post?.id&&title.value===(post?.title||'')&&body.value===(post?.body||'')&&category.value===(post?.category||categories[0]?.category_key||'')&&state.value===(post?.status||'draft');}
 function render(){
  list.replaceChildren();archiveList.replaceChildren();const query=search.value.trim().toLowerCase(),visible=posts.filter(p=>(filter.value==='all'||p.status===filter.value)&&[p.title,p.body,p.category].join(' ').toLowerCase().includes(query));
  visible.sort((a,b)=>sort.value==='title'?a.title.localeCompare(b.title):sort.value==='status'?a.status.localeCompare(b.status):Number(b.updated_at)-Number(a.updated_at));
  const card=(p)=>{const item=el('article',undefined,'cp-v2-news-card');const meta=el('div',undefined,'cp-v2-news-meta');meta.append(el('span',p.status,'cp-v2-news-badge'),el('span',categories.find(c=>c.category_key===p.category)?.label||p.category),el('span','Revision '+p.version));item.append(meta,el('h4',p.title),el('p','Updated '+time(p.updated_at)));const buttons=el('div',undefined,'cp-v2-company-actions');
   if(rights.edit&&(p.status==='draft'||rights.publish)){const edit=el('button','Edit article');edit.type='button';edit.dataset.newsMutation='edit';edit.onclick=()=>selectPost(p);buttons.append(edit);const remove=el('button','Delete article');remove.type='button';remove.dataset.newsMutation='delete';remove.onclick=()=>deleteArticle(p,item);buttons.append(remove);}
   if(p.status==='published'){const view=el('a','View public article ↗');view.href='https://www.dunerealms.com/news-archive.html?post='+encodeURIComponent(p.id);view.target='_blank';view.rel='noopener';buttons.append(view);const share=el('a','Draft post for X ↗');share.href='https://x.com/intent/post?text='+encodeURIComponent(p.title+'\n\n'+view.href+'\n#DuneRealms #Minecraft');share.target='_blank';share.rel='noopener';share.title='Review the draft and publish manually in X.';buttons.append(share);}
   item.append(buttons);return item;
  };
  renderTable(list,visible,registerPage,value=>{registerPage=value;render();});
  renderTable(archiveList,posts.filter(p=>p.status!=='draft'),archivePage,value=>{archivePage=value;render();});
  function renderTable(target,records,page,setPage){
   const pages=Math.max(1,Math.ceil(records.length/10));page=Math.min(page,pages);const table=el('table',undefined,'cp-v2-company-table'),head=el('thead'),heading=el('tr');
   for(const label of ['Article','Category','Status','Updated','Details']){const th=el('th',label);th.scope='col';heading.append(th);}head.append(heading);table.append(head);const tbody=el('tbody');
   for(const post of records.slice((page-1)*10,page*10)){const row=el('tr');row.dataset.standing=post.status;row.append(el('td',post.title),el('td',categories.find(c=>c.category_key===post.category)?.label||post.category),el('td',post.status),el('td',time(post.updated_at)));const cell=el('td'),details=el('details');details.append(el('summary','Details & actions'),card(post));const content=el('article');articlePreview(content,post.title,post.body);details.append(content);cell.append(details);row.append(cell);tbody.append(row);}
   if(!records.length){const row=el('tr'),cell=el('td','No articles match this view.');cell.colSpan=5;row.append(cell);tbody.append(row);}table.append(tbody);const wrap=el('div',undefined,'cp-v2-company-table-wrap');wrap.append(table);const nav=el('div',undefined,'cp-v2-company-actions'),prev=el('button','Previous'),next=el('button','Next');prev.type=next.type='button';prev.disabled=page<=1;next.disabled=page>=pages;prev.onclick=()=>setPage(page-1);next.onclick=()=>setPage(page+1);nav.append(prev,el('span','Page '+page+' of '+pages),next);target.append(wrap,nav);
  }
  count.textContent=visible.length+' of '+posts.length+' loaded articles · latest 200 maximum';updateControls();
 }
 async function read(path,signal){const r=await fetcher(path,{method:'GET',credentials:'same-origin',cache:'no-store',headers:{Accept:'application/json'},signal});const data=await r.json();if(!r.ok)throw Object.assign(Error(data.message||'Newsroom unavailable.'),{status:r.status});return data;}
 async function load({keepEditor=true,savedId=null}={}){
  readController?.abort();const controller=new AbortController();readController=controller;const gen=++readGeneration;const timeout=setTimeout(()=>controller.abort(),15000);mark('Loading authorised newsroom records…');refresh.disabled=true;
  try{const session=await read('/api/auth/session',controller.signal);if(!active||gen!==readGeneration)return;rights=newsroomRights(session.user);if(!rights.view){posts=[];categories=[];render();throw Object.assign(Error('Newsroom view permission is required.'),{status:403});}
   const data=validateNewsroom(await read('/api/cp/posts',controller.signal));if(!active||gen!==readGeneration)return;posts=data.posts;categories=data.categories;const selected=category.value;category.replaceChildren();for(const c of categories){const option=el('option',c.label);option.value=c.category_key;category.append(option);}if(selected)category.value=selected;
   if(savedId){current=posts.find(p=>p.id===savedId)||null;if(current){title.value=current.title;body.value=current.body;category.value=current.category;state.value=current.status;editorTitle.textContent='Editing: '+current.title;}}
   else if(!keepEditor){current=null;title.value='';body.value='';state.value='draft';}
   render();previewNow();mark(posts.length+' articles loaded.');
  }catch(error){if(active&&gen===readGeneration){posts=[];list.replaceChildren();archiveList.replaceChildren();if([401,403].includes(error.status)){rights={view:false,edit:false,publish:false};current=null;title.value='';body.value='';category.replaceChildren();previewBody.replaceChildren();}mark(controller.signal.aborted?'Loading timed out. Refresh to try again.':error.message);}}
  finally{clearTimeout(timeout);if(active&&gen===readGeneration){refresh.disabled=false;updateControls();}}
 }
 async function write(path,payload){
  const controller=new AbortController();pending.add(controller);const timeout=setTimeout(()=>controller.abort(),20000);
  try{const response=await fetcher(path,{method:'POST',credentials:'same-origin',headers:{'Content-Type':'application/json',Accept:'application/json'},body:JSON.stringify(payload),signal:controller.signal});let data;try{data=await response.json();}catch{throw Object.assign(Error('The service response could not be confirmed. Check the register.'),{uncertain:true});}if(!response.ok)throw Object.assign(Error(data.message||'The article could not be saved.'),{status:response.status,uncertain:response.status>=500});if(data.ok!==true)throw Object.assign(Error('The result could not be confirmed. Check the register.'),{uncertain:true});return data;
  }catch(error){if(!error.status)error.uncertain=true;throw error;}finally{clearTimeout(timeout);pending.delete(controller);}
 }
 function writeFailure(error){if(!active)return;if(error.uncertain){uncertain=true;recovery.hidden=false;checked.checked=false;resume.disabled=true;}if([401,403].includes(error.status))rights={view:false,edit:false,publish:false};mark(error.status===409?'This article changed elsewhere. Your text is preserved. Refresh the register and open the latest revision before saving.':error.message);}
 form.onsubmit=async event=>{event.preventDefault();if(busy||uncertain||!form.reportValidity())return;let payload;try{payload=newsPayload({title:title.value,body:body.value,category:category.value,status:state.value},current,categories,rights);if((payload.status!=='draft'||current&&current.status!=='draft')&&!consent.checked)throw Error('Confirm the publication or archive action.');}catch(error){mark(error.message);return;}busy=true;updateControls();mark('Saving article…');try{const data=await write('/api/cp/posts/save',payload);if(!active)return;if(!uuid.test(data.id||''))throw Object.assign(Error('Article reference could not be confirmed. Check the register.'),{uncertain:true});await load({savedId:data.id});consent.checked=false;mark('Article saved'+(payload.status==='published'?' and published':payload.status==='archived'?' and archived':' as a draft')+'.');}catch(error){writeFailure(error);}finally{busy=false;if(active)updateControls();}};
 function deleteArticle(post,card){if(busy||uncertain||!rights.edit||post.status!=='draft'&&!rights.publish)return;card.querySelector('.cp-v2-news-delete')?.remove();const box=el('div',undefined,'cp-v2-news-delete'),check=el('input');check.type='checkbox';const label=el('label',' I confirm deletion of “'+post.title+'”. The audit record is retained.');label.prepend(check);const remove=el('button','Confirm deletion'),cancel=el('button','Cancel');remove.type=cancel.type='button';remove.disabled=true;check.onchange=()=>remove.disabled=!check.checked;cancel.onclick=()=>box.remove();remove.onclick=async()=>{if(!check.checked||busy)return;busy=true;remove.disabled=true;cancel.disabled=true;updateControls();try{await write('/api/cp/posts/delete',{id:post.id,version:Number(post.version)});if(!active)return;if(current?.id===post.id){current=null;title.value='';body.value='';state.value='draft';}await load();mark('Article deleted; audit record retained.');}catch(error){writeFailure(error);}finally{busy=false;if(active){updateControls();cancel.disabled=false;}}};box.append(label,remove,cancel);card.append(box);}
 refresh.onclick=()=>void load();create.onclick=clear.onclick=()=>selectPost(null);search.oninput=filter.onchange=sort.onchange=()=>{registerPage=1;render();};form.oninput=previewNow;state.onchange=()=>{consent.checked=false;previewNow();};consent.onchange=updateControls;
 updateControls();void load();return()=>{active=false;readGeneration++;readController?.abort();for(const controller of pending)controller.abort();rootBox.remove();};
}
