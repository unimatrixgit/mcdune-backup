import {element as el} from './cp-v2-page-template.mjs';

// One in-page dossier, reused by Personal, Reputation, clan and office views.
// Opening a dossier never starts, claims or executes its underlying action.
export function createProgressionDialog(host,{onClose=()=>{}}={}){
 let dialog=null,content=null,titleNode=null,closeButton=null,feedback=null,restoreFocus=null,disposed=false;
 if(!document.querySelector?.('link[data-progression-dialog]')){const css=el('link');css.rel='stylesheet';css.href=new URL('./cp-v2-progression-dialog.css',import.meta.url).href;css.dataset.progressionDialog='';document.head?.append(css);}
 function ensure(){
  if(dialog)return;
  dialog=el('dialog',undefined,'progression-dialog');dialog.setAttribute('aria-label','Quest or decision details');
  const bar=el('header',undefined,'progression-dialog-bar');titleNode=el('strong');closeButton=el('button','Close ×');closeButton.type='button';closeButton.setAttribute('aria-label','Close details');closeButton.onclick=()=>dialog.close();bar.append(titleNode,closeButton);feedback=el('p',undefined,'progression-dialog-message');feedback.hidden=true;feedback.setAttribute('role','alert');content=el('div',undefined,'progression-dialog-scroll');dialog.append(bar,feedback,content);
  dialog.addEventListener('close',()=>{onClose();const target=typeof restoreFocus==='function'?restoreFocus():restoreFocus;if(target?.isConnected)target.focus();});
  dialog.addEventListener('click',event=>{if(event.target!==dialog)return;const r=dialog.getBoundingClientRect();if(event.clientX<r.left||event.clientX>r.right||event.clientY<r.top||event.clientY>r.bottom)dialog.close();});
  host.append(dialog);
 }
 return {
  show(pane,{title='Details',channel='shared',returnFocus=null}={}){
   if(disposed)return;ensure();const alreadyOpen=dialog.open,scroll=content.scrollTop;
   const focused=content.contains(document.activeElement)?[...content.querySelectorAll('button,input,select,a')].indexOf(document.activeElement):-1;
   titleNode.textContent=title;dialog.setAttribute('aria-label',title);dialog.dataset.channel=channel;restoreFocus=returnFocus||restoreFocus||document.activeElement;content.replaceChildren(pane);if(!alreadyOpen)feedback.hidden=true;
   if(!alreadyOpen){dialog.showModal();closeButton.focus();}else{content.scrollTop=scroll;if(focused>=0){const target=content.querySelectorAll('button,input,select,a')[focused];if(target&&!target.disabled)target.focus({preventScroll:true});}}
  },
  card(pane,{title,art,summary='Open details',channel='shared'}={}){
   const card=el('button',undefined,'progression-dossier-card');card.type='button';card.dataset.channel=channel;card.setAttribute('aria-haspopup','dialog');
   if(art){const image=el('img');image.src=art;image.alt='';image.loading='lazy';card.append(image);}card.append(el('strong',title),el('span',summary));card.onclick=()=>this.show(pane,{title,channel,returnFocus:card});return card;
  },
  message(text){if(dialog?.open){feedback.textContent=text;feedback.hidden=false;}},
  close(){if(dialog?.open)dialog.close();},
  dispose(){disposed=true;if(dialog){if(dialog.open)dialog.close();dialog.remove();dialog=null;}}
 };
}
