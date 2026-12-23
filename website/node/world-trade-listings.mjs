import {minecraftItemOrigin,publicMinecraftListing} from './minecraft-item-payload.mjs';
import {worldTradeSnapshot} from './world-trade-governance.mjs';
export async function visibleTradeListings(db,rows,{mine=false,now=Date.now(),hqSecret=''}={}){
 const policy=db?.worldTradeEnabled?await worldTradeSnapshot(db,now):{},out=[];
 for(const row of rows){const world=minecraftItemOrigin(row.payload,row.material),rule=policy[world];if(!mine&&rule?.embargoUntil>now)continue;out.push({...publicMinecraftListing(row,{hqSecret}),...(world?{creationWorld:world}:{}),levyPercent:rule?.percent||0,...(mine&&rule?.embargoUntil>now?{suspendedUntil:rule.embargoUntil}:{})});}return out;
}
