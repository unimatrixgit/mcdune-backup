import {readFile} from 'node:fs/promises';
import {identity} from '../node/auth.mjs';
import {can} from '../node/permissions.mjs';
export function createItemRegister(db,{authenticate=request=>identity(request,db),allowed=user=>can(db,user,'web.menu.items'),readCatalogue=()=>readFile(new URL('../web/assets/items/catalogue-v1.json',import.meta.url),'utf8'),publishedDesigns=async()=>[]}={}){
 return async request=>{
  const reply=(body,status=200)=>Response.json(body,{status,headers:{'Cache-Control':'private, no-store',Vary:'Cookie'}});
  if(request.method!=='GET')return reply({message:'Method not allowed'},405);
  const user=await authenticate(request);if(!user)return reply({message:'Sign in first.'},401);if(!await allowed(user))return reply({message:'Item registry access required.'},403);
  try{const data=JSON.parse(await readCatalogue());if(data.schemaVersion!==1||!Array.isArray(data.items)||data.items.length>1000||!Array.isArray(data.qualityTiers))throw Error();const hq=(await publishedDesigns()).map(({keyId,design,template})=>({id:keyId,name:design.name,quality:design.quality,equipmentMark:design.equipmentMark,baseMaterial:template.material.toUpperCase(),image:template.image,lore:design.lore.map(line=>line.text),enchantments:design.enchantments,kind:'hq'}));const items=new Map([...hq,...data.items].map(item=>[item.id,item]));for(const tier of [{key:'mythic',label:'Mythic',color:'#e69b70'},{key:'relic',label:'Relic',color:'#efb231'}])if(hq.some(item=>item.quality===tier.key)&&!data.qualityTiers.some(t=>t.key===tier.key))data.qualityTiers.push(tier);return reply({...data,items:[...items.values()].slice(0,1000)});}catch{return reply({message:'The published item catalogue is temporarily unavailable.'},503);}
 };
}
