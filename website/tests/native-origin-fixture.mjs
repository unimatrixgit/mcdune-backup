import {gzipSync} from 'node:zlib';
const text=value=>{const bytes=Buffer.from(value),size=Buffer.alloc(2);size.writeUInt16BE(bytes.length);return Buffer.concat([size,bytes]);};
const compound=value=>Buffer.concat([...Object.entries(value).map(([key,v])=>Buffer.concat([Buffer.from([typeof v==='string'?8:10]),text(key),typeof v==='string'?text(v):compound(v)])),Buffer.from([0])]);
export function originPayload(world,material='diamond',extra={}){return gzipSync(Buffer.concat([Buffer.from([10]),text(''),compound({id:'minecraft:'+material,components:{'minecraft:custom_data':{PublicBukkitValues:{...(world?{'dunerealms:origin_world':world}:{}),...extra}}}})])).toString('base64');}
