// Operator CLI only; no web session or bearer token is created.
import {writeFileSync,renameSync} from 'node:fs';
if(process.getuid?.()!==0)throw Error('Explicit server administrator authority required');
process.loadEnvFile('/home/dunerealms/.config/dunerealms.env');
const base='/home/dunerealms/apps/dunerealms/current/node/';
const {openDatabase}=await import(base+'mysql.mjs'),{accessFor}=await import(base+'permissions.mjs');
const db=await openDatabase(process.env);
try{
 const user=await db.prepare('SELECT id,username,display_name,role FROM site_accounts WHERE LOWER(username)=?').bind('unimatrix999').first();
 if(!user)throw Error('Owner account unavailable');
 const access=await accessFor(db,user);
 if(!access.nodes.includes('web.tickets.dev')||!access.nodes.includes('web.ranks.manage')&&!access.nodes.includes('cp.ranks.manage'))throw Error('Current owner Dev authority unavailable');
 const identity={id:user.id,username:user.username,displayName:user.display_name,ranks:access.ranks,permissions:access.nodes,nativePermissionManagement:access.organisation?.mode!=='active'};
 const tmp='/tmp/.dune-dev-example-identity-'+process.pid+'.json';writeFileSync(tmp,JSON.stringify(identity),{mode:0o600,flag:'wx'});renameSync(tmp,'/tmp/dune-dev-example-identity.json');
 console.log(JSON.stringify({verified:true,username:user.username,source:'current central account and accessFor',webSessionCreated:false}));
}finally{await db.close();}
