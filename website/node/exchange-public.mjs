import {handleExchange} from '../worker/exchange-api.mjs';
export function createPublicExchange(db,settings,{gateway=handleExchange}={}){return async request=>{
 if(request.method!=='GET')return Response.json({error:'method_not_allowed'},{status:405});
 const setting=await db.prepare('SELECT setting_value FROM website_settings WHERE setting_key=?').bind('exchange_public_enabled').first();
 if(setting?.setting_value==='false')return Response.json({error:'market_paused',message:'Website market listings are temporarily paused.'},{status:503,headers:{'Cache-Control':'no-store'}});
 return gateway(request,settings);
};}
