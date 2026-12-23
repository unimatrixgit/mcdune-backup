export const TERMS_VERSION='2026-11-05-v1';
import {identity} from './auth.mjs';
export const FIRST_LOGIN_SCHEMA=`CREATE TABLE IF NOT EXISTS site_first_login(user_id CHAR(36) PRIMARY KEY,password_changed INTEGER NOT NULL DEFAULT 0,created_at BIGINT NOT NULL)`;
export async function firstLoginState(db,user){
 if(!user)return null;
 const row=await db.prepare('SELECT password_changed FROM site_first_login WHERE user_id=?').bind(user.id).first();if(!row)return null;
 const email=await db.prepare('SELECT address,verified_at FROM site_contact_emails WHERE user_id=?').bind(user.id).first();
 const passwordRequired=!Number(row.password_changed),emailOverride=typeof email?.address==='string'&&email.address.trim().toLowerCase()==='no_reply@dunerealms.com',emailRequired=!emailOverride&&(!email?.verified_at||!email.address);
 const accepted=await db.prepare('SELECT version FROM site_terms_acceptances WHERE user_id=? AND version=?').bind(user.id,TERMS_VERSION).first();const termsRequired=!accepted;
 return passwordRequired||emailRequired||termsRequired?{passwordRequired,emailRequired,termsRequired}:null;
}
export async function firstLoginGate(request,db){
 const path=new URL(request.url).pathname;if(!path.startsWith('/api/')&&!path.startsWith('/sso/')&&!path.startsWith('/git/'))return null;
 if(['/api/auth/login','/api/auth/logout','/api/auth/session','/api/auth/password','/api/auth/terms','/api/account/email'].includes(path))return null;
 const state=await firstLoginState(db,await identity(request,db));return state?Response.json({message:'Complete your first sign-in: '+[state.passwordRequired?'change your password':null,state.emailRequired?'verify your email address':null,state.termsRequired?'accept the terms':null].filter(Boolean).join(', ')+'.',firstLogin:state,securityUrl:'https://cp.dunerealms.com/#security'},{status:428,headers:{'Cache-Control':'no-store'}}):null;
}

export async function initializeFirstLogin(db){await db.prepare(FIRST_LOGIN_SCHEMA).run();await db.prepare('CREATE TABLE IF NOT EXISTS site_terms_acceptances(user_id CHAR(36) NOT NULL,version VARCHAR(64) NOT NULL,accepted_at BIGINT NOT NULL,PRIMARY KEY(user_id,version))').run();}
export function createFirstLoginTerms(db,origin){return async request=>{const headers={'Cache-Control':'no-store'},reply=(data,status)=>Response.json(data,{status,headers});if(request.method!=='POST')return reply({message:'Method not allowed'},405);const user=await identity(request,db);if(!user)return reply({message:'Sign in first.'},401);if(request.headers.get('Origin')!==origin)return reply({message:'Request origin rejected.'},403);let body;try{body=await request.json();}catch{return reply({message:'Send valid JSON.'},400);}if(body.accepted!==true||body.version!==TERMS_VERSION)return reply({message:'Confirm the current Terms of Service.'},400);await db.prepare('INSERT INTO site_terms_acceptances(user_id,version,accepted_at) VALUES(?,?,?) ON CONFLICT(user_id,version) DO UPDATE SET accepted_at=excluded.accepted_at').bind(user.id,TERMS_VERSION,Date.now()).run();return reply({ok:true},200);};}
