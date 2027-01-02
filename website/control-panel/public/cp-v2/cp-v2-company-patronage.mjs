import {mountPatronage} from './cp-v2-patronage.mjs';
export function mountCompanyPatronage(host,options={}){return mountPatronage(host,{...options,kind:'company'});}
