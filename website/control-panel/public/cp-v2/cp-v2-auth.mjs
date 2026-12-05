import {element as el} from './cp-v2-page-template.mjs';
import {mountSecurity} from './cp-v2-security.mjs';
export function safeCPReturn(value){return typeof value==='string'&&!/[\\\r\n]/.test(value)&&(/^\/sso\/authorize\?/.test(value)||/^\/(?:memorial-login\?slug|profile-login\?username)=[a-z0-9_\-]{3,64}$/.test(value))?value:null;}
export async function startCPAuthentication(onReady,{fetcher=fetch,locationTarget=location}={}){
 const layout=document.querySelector('.layout'),portals=document.querySelector('#portals'),mobile=document.querySelector('.mobile-tools');
 const host=el('section',undefined,'cp-v2-auth'),bar=el('div',undefined,'cp-v2-account-bar');const banner=document.querySelector('.command-banner');if(banner)banner.after(bar,host);else document.body.prepend(bar,host);
 const hideWorkspaces=hidden=>{layout.hidden=portals.hidden=mobile.hidden=hidden;};hideWorkspaces(true);
 const request=async(path,payload)=>{const r=await fetcher('/api/'+path,{credentials:'same-origin',cache:'no-store',signal:AbortSignal.timeout(20000),...(payload===undefined?{}:{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify(payload)})});const d=await r.json();if(!r.ok)throw Error(d.message||'Your request could not be completed.');return d;};
 const status=el('p','Opening your account…');status.setAttribute('role','status');host.append(status);
 try{
  const session=await request('auth/session');
  if(!session.authenticated){showSignIn();return;}
  const signout=el('button','Sign out');signout.type='button';signout.onclick=async()=>{signout.disabled=true;try{await request('auth/logout',{});locationTarget.reload();}catch(error){status.textContent=error.message;host.hidden=false;signout.disabled=false;}};bar.append(el('span',session.user.username+' · '+(session.user.rankLabel||'Citizen')),signout);
  if(session.user.firstLogin){showOnboarding();return;}
  const target=safeCPReturn(new URL(locationTarget.href).searchParams.get('return_to'));if(target){locationTarget.replace(target);return;}
  host.hidden=true;hideWorkspaces(false);onReady(session.user);
 }catch(error){status.textContent=error.message;const retry=el('button','Try again');retry.type='button';retry.onclick=()=>locationTarget.reload();host.append(retry);}
 function showSignIn(){
  host.replaceChildren();const art=el('img');art.src='https://www.dunerealms.com/assets/nav-account-v2.webp';art.alt='';art.width=art.height=96;host.append(art,el('p','YOUR PLACE IN THE IMPERIAL LEDGER','cp-v2-auth-eyebrow'),el('h1','Citizen Passport'),el('p','Sign in to your DuneRealms account.'));
  const tabs=el('div',undefined,'cp-v2-company-actions'),login=el('button','Sign in'),register=el('button','Create account');login.type=register.type='button';tabs.append(login,register);
  const form=el('form'),name=el('input'),password=el('input');name.name='username';name.autocomplete='username';name.required=true;name.minLength=3;name.maxLength=32;name.pattern='[A-Za-z0-9_]{3,32}';password.name='password';password.type='password';password.autocomplete='current-password';password.required=true;
  const field=(label,input)=>{const node=el('label',label);node.append(input);return node;};form.append(field('DuneRealms name',name),field('Password',password));
  const age=el('select');age.name='ageBand';for(const [value,label]of [['','Choose your age category'],['under15','Under 15'],['15to17','15–17'],['18plus','18 or older']]){const option=el('option',label);option.value=value;age.append(option);}const ageField=field('Age category',age);ageField.hidden=true;age.disabled=true;
  const bio=el('textarea');bio.name='bio';bio.minLength=10;bio.maxLength=1000;bio.rows=4;const bioField=field('Biography · required · 10–1,000 characters',bio);
  const send=el('button','Sign in');send.type='submit';const feedback=el('p');feedback.setAttribute('role','status');form.append(ageField,bioField,send,feedback);host.append(tabs,form);let mode='login';
  const select=value=>{mode=value;ageField.hidden=age.disabled=bioField.hidden=bio.disabled=value!=='register';age.required=bio.required=value==='register';password.autocomplete=value==='register'?'new-password':'current-password';send.textContent=value==='register'?'Create account':'Sign in';login.setAttribute('aria-pressed',String(value==='login'));register.setAttribute('aria-pressed',String(value==='register'));feedback.textContent='';};login.onclick=()=>select('login');register.onclick=()=>select('register');select('login');
  form.onsubmit=async event=>{event.preventDefault();if(send.disabled)return;if(mode==='register'&&bio.value.trim().length<10){feedback.textContent='Write a biography of at least 10 characters.';bio.focus();return;}send.disabled=true;feedback.textContent='Opening your passport…';try{await request('auth/'+mode,{username:name.value.trim(),password:password.value,...(mode==='register'?{ageBand:age.value,bio:bio.value.trim()}:{})});password.value='';locationTarget.reload();}catch(error){password.value='';feedback.textContent=error.message;send.disabled=false;password.focus();}};
 }
 function showOnboarding(){
  host.replaceChildren(el('h1','Complete your Citizen Passport'),el('p','Complete the required account security steps to continue.'));const security=el('div');host.append(security);mountSecurity(security,{fetcher});
  const terms=el('section',undefined,'cp-v2-personal-box'),details=el('details'),summary=el('summary','Read the Terms of Service'),frame=el('iframe');frame.src='/terms.html';frame.title='Terms of Service';frame.style.cssText='width:100%;height:350px;border:0';details.append(summary,frame);
  const form=el('form'),label=el('label'),check=el('input');check.type='checkbox';check.required=true;label.append(check,document.createTextNode(' I accept the Terms of Service.'));const submit=el('button','Accept terms'),feedback=el('p');submit.type='submit';form.append(label,submit,feedback);form.onsubmit=async event=>{event.preventDefault();submit.disabled=true;try{await request('auth/terms',{accepted:check.checked,version:'2026-11-05-v1'});feedback.textContent='Terms accepted.';}catch(error){feedback.textContent=error.message;}finally{submit.disabled=false;}};
  const finish=el('button','Check completed steps & continue');finish.type='button';finish.onclick=()=>locationTarget.reload();terms.append(details,form,finish);host.append(terms);
 }
}
