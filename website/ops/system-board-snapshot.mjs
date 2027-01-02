// Read-only CLI snapshot for the native MyBB publisher. No accounts, keys or
// credentials are emitted, and no central schema initialization is performed.
import mysql from 'mysql2/promise';
const env=process.env;
const db=await mysql.createConnection({host:env.DB_HOST||'127.0.0.1',port:Number(env.DB_PORT||3306),user:env.DB_USER,password:env.DB_PASSWORD,database:env.DB_NAME,charset:'utf8mb4',multipleStatements:false});
try{
 const [clans]=await db.execute("SELECT id,name FROM site_clans WHERE active=1 ORDER BY id");
 const [companies]=await db.execute("SELECT id,name FROM corrino_companies WHERE status='active' ORDER BY id");
 console.log(JSON.stringify({organisations:[...clans.map(row=>({kind:'clan',...row})),...companies.map(row=>({kind:'company',...row}))]}));
}finally{await db.end();}
