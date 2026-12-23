import {gameAuthorized,validUuid,json} from './game-link.mjs';
import {can} from './permissions.mjs';
import {createItemDesigns} from './item-designs.mjs';
import {itemDesignTemplate} from '../control-panel/public/item-design-model.mjs';

// Staff preview only. This read cannot publish a definition, give an item or
// manufacture a sale/quest delivery receipt.
export function createGameItemDesignAPI(db,keys,settings={},dependencies={}){
 const allowed=dependencies.allowed||(actor=>can(db,actor,'web.items.manage'));
 const service=keys?createItemDesigns(db,keys,{authorize:allowed}):null;
 return async request=>{
  if(!gameAuthorized(request,settings))return json({message:'Unauthorized'},401);
  const url=new URL(request.url);if(request.method!=='POST'||url.pathname!=='/internal/game/item-designs')return json({message:'Item preview route not found.'},404);
  if(url.search||!/^application\/json(?:;|$)/i.test(request.headers.get('content-type')||''))return json({message:'Use a JSON item preview request without identity overrides.'},400);
  const reader=request.body?.getReader();if(!reader)return json({message:'Item preview required.'},400);let input;
  try{const chunks=[];let bytes=0;while(true){const {done,value}=await reader.read();if(done)break;bytes+=value.byteLength;if(bytes>4096){await reader.cancel();return json({message:'Item preview request too large.'},413);}chunks.push(value);}input=JSON.parse(Buffer.concat(chunks).toString('utf8'));}catch{return json({message:'Invalid item preview request.'},400);}finally{reader.releaseLock();}
  if(!input||typeof input!=='object'||Array.isArray(input)||Object.keys(input).length!==4||!['action','uuid','id','revision'].every(key=>Object.hasOwn(input,key))||input.action!=='preview'||!validUuid(input.uuid)||!validUuid(input.id)||!Number.isSafeInteger(input.revision)||input.revision<1||input.revision>999999)return json({message:'Choose a saved item definition and its exact revision.'},400);
  const actors=await db.query("SELECT a.id,a.username,a.role FROM site_accounts a JOIN site_game_links l ON l.user_id=a.id WHERE LOWER(l.minecraft_uuid)=? AND a.password_hash NOT LIKE '!%' AND a.role NOT IN ('system_account','official_account','memorial')",[input.uuid]);
  if(actors.length!==1||!validUuid(actors[0].id)||!await allowed(actors[0],db))return json({message:'Current item-editor authority and a linked personal account are required.'},403);
  if(!service)return json({message:'The item definition key service is unavailable.'},503);
  try{const saved=await service.version(actors[0],input);return json({ok:true,schema:1,playerUuid:input.uuid,id:saved.id,revision:saved.revision,keyId:saved.keyId,state:saved.state,design:saved.design,template:itemDesignTemplate(saved.design.templateId)});}
  catch(error){return json({message:error instanceof TypeError?error.message:'This saved item revision is unavailable. Refresh the item editor.'},409);}
 };
}
