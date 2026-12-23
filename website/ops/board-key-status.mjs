// Read-only publication receipts. Never emit key codes or signing material.
import mysql from 'mysql2/promise';
import {currentBoardKeyStates} from '../node/board-state-keys.mjs';
const env=process.env,connection=await mysql.createConnection({host:env.DB_HOST||'127.0.0.1',port:Number(env.DB_PORT||3306),user:env.DB_USER,password:env.DB_PASSWORD,database:env.DB_NAME,charset:'utf8mb4',multipleStatements:false});
const db={query:async(sql,args=[])=>{if(!/^SELECT\b/.test(sql))throw Error('Read-only receipt inspection');return (await connection.execute(sql,args))[0];}};
try{
 const rows=await db.query('SELECT organisation_kind kind,organisation_id id,key_id,revision,delivery_state,applied_revision,native_json FROM jarvis_board_states ORDER BY organisation_kind,organisation_id');
 const checked=await currentBoardKeyStates(db,rows.map(r=>({kind:r.kind,id:r.id})),{includeArchived:true});
 const records=rows.map(r=>({kind:r.kind,id:r.id,keyId:r.key_id,revision:Number(r.revision),state:r.delivery_state,appliedRevision:Number(r.applied_revision),native:r.native_json?JSON.parse(r.native_json):null,validKey:checked.has(r.kind+':'+r.id)}));
 const applied=records.length>0&&records.every(r=>r.validKey&&r.state==='applied'&&r.appliedRevision===r.revision&&r.native&&[r.native.forumId,r.native.memberGroupId,r.native.leaderGroupId].every(n=>Number.isSafeInteger(n)&&n>0));
 console.log(JSON.stringify({readOnly:true,applied,records}));if(process.argv.includes('--require-applied')&&!applied)process.exitCode=1;
}finally{await connection.end();}
