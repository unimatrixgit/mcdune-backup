import {element as el} from './cp-v2-page-template.mjs';
function action(title,handler){const button=el('button',title);button.type='button';button.onclick=handler;return button;}
export function confirmAction(title,message){return new Promise(resolve=>{const dialog=el('dialog',undefined,'codex-exchange-dialog');let confirmed=false;dialog.append(el('h3',title),el('p',message),action('Cancel',()=>dialog.close()),action('Confirm',()=>{confirmed=true;dialog.close();}));dialog.onclose=()=>{dialog.remove();resolve(confirmed);};document.body.append(dialog);dialog.showModal();});}
