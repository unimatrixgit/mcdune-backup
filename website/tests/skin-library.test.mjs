import assert from 'node:assert/strict';
import {test} from 'node:test';
import {crc32,deflateSync} from 'node:zlib';
import {createSkinLibrary} from '../node/skin-library.mjs';

const origin='https://cp.dunerealms.com';
const path='/api/tailor/library';
function chunk(name,data){
 const type=Buffer.from(name),head=Buffer.alloc(4),tail=Buffer.alloc(4);
 head.writeUInt32BE(data.length);
 tail.writeUInt32BE(crc32(Buffer.concat([type,data])));
 return Buffer.concat([head,type,data,tail]);
}
const header=Buffer.alloc(13);
header.writeUInt32BE(64);
header.writeUInt32BE(64,4);
header[8]=8;
header[9]=6;
const pixels=chunk('IDAT',deflateSync(Buffer.alloc(257*64)));
const png=Buffer.concat([Buffer.from('89504e470d0a1a0a','hex'),chunk('IHDR',header),pixels,chunk('IEND',Buffer.alloc(0))]);

function library(){
 const rows=new Map(),accounts=new Set(['user','staff']);
 let locked=null;
 const db={
  async query(sql,args){
   if(sql.startsWith('SELECT id,name')){
    return [...rows.values()].filter(row=>row.owner===args[0]).map(({id,name})=>({id,name}));
   }
   if(sql.startsWith('DELETE')){
    assert.match(sql,/WHERE id=\? AND owner_id=\?/);
    if(rows.get(args[0])?.owner===args[1])rows.delete(args[0]);
    return;
   }
   assert.match(sql,/^INSERT INTO site_skin_library/);
   const [id,owner,name,png]=args;
   assert.equal(owner,locked);
   rows.set(id,{id,owner,name,png});
  },
  async first(sql,args){
   if(sql.startsWith('SELECT png')){
    assert.match(sql,/WHERE id=\? AND owner_id=\?/);
    const row=rows.get(args[0]);
    return row?.owner===args[1]?row:null;
   }
   if(sql.includes('FOR UPDATE')){
    locked=args[0];
    return accounts.has(locked)?{id:locked}:null;
   }
   assert.match(sql,/COUNT/);
   assert.equal(locked,args[0]);
   return {total:[...rows.values()].filter(row=>row.owner===args[0]).length};
  },
  async transaction(run){
   try{return await run(db);}finally{locked=null;}
  }
 };
 const handle=createSkinLibrary(db,{origin,authenticate:r=>{
  const id=r.headers.get('x-test-account');
  return id?{id,role:id==='staff'?'staff':'player'}:null;
 }});
 const request=(id,method='GET',suffix='',body,headers={})=>handle(new Request(origin+path+suffix,{
  method,headers:{...(id?{'x-test-account':id}:{}),origin,'content-type':'image/png',
   'x-skin-name':encodeURIComponent('Arrakis traveller'),...headers},body
 }));
 return {request,rows,accounts};
}

test('players and staff can each save private skins and cannot read or delete each other’s uploads',async()=>{
 const {request}=library();
 assert.equal((await request(null)).status,401);
 const player=await request('user','POST','',png),staff=await request('staff','POST','',png);
 assert.equal(player.status,201);
 assert.equal(staff.status,201);
 const playerSkin=await player.json(),staffSkin=await staff.json();
 assert.match(playerSkin.id,/^[a-f0-9]{12}$/);
 assert.deepEqual(await (await request('user')).json(),{skins:[playerSkin]});
 assert.deepEqual(await (await request('staff')).json(),{skins:[staffSkin]});
 const ownerRead=await request('user','GET','/'+playerSkin.id);
 assert.equal(ownerRead.headers.get('cache-control'),'private, no-store');
 assert.equal(ownerRead.headers.get('cross-origin-resource-policy'),'same-origin');
 assert.deepEqual(Buffer.from(await ownerRead.arrayBuffer()),png);
 assert.equal((await request('staff','GET','/'+playerSkin.id)).status,404);
 assert.equal((await request('staff','DELETE','/'+playerSkin.id)).status,200);
 assert.equal((await request('user','GET','/'+playerSkin.id)).status,200);
 assert.equal((await request('user','DELETE','/'+playerSkin.id)).status,200);
 assert.equal((await request('user','GET','/'+playerSkin.id)).status,404);
});

test('rejects cross-origin writes, oversized bodies and invalid PNGs before storage',async()=>{
 const {request,rows}=library();
 assert.equal((await request('user','POST','',png,{origin:'https://other.example'})).status,403);
 assert.equal((await request('user','POST','',png,{'content-length':'65537'})).status,413);
 assert.equal((await request('user','POST','',Buffer.alloc(65537))).status,413);
 assert.equal((await request('user','POST','',Buffer.from('not a png'))).status,400);
 assert.equal(rows.size,0);
});

test('upload limit is account scoped and stale sessions cannot create orphaned rows',async()=>{
 const {request,rows,accounts}=library();
 for(let i=0;i<32;i++)assert.equal((await request('user','POST','',png)).status,201);
 assert.equal((await request('user','POST','',png)).status,409);
 assert.equal((await request('staff','POST','',png)).status,201);
 accounts.delete('staff');
 assert.equal((await request('staff','POST','',png)).status,401);
 assert.equal(rows.size,33);
});
