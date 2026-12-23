import mysql from 'mysql2/promise';
import {readFile} from 'node:fs/promises';
export function mysqlSql(sql) {
  return sql.replace(/ON CONFLICT\([a-z_, ]+\) DO UPDATE SET /gi,'ON DUPLICATE KEY UPDATE ')
    .replace(/excluded\.([a-z_]+)/gi,'VALUES($1)');
}
export async function openDatabase(env) {
  const pool=mysql.createPool({host:env.DB_HOST||'127.0.0.1',port:Number(env.DB_PORT||3306),user:env.DB_USER,
    password:env.DB_PASSWORD,database:env.DB_NAME,connectionLimit:5,charset:'utf8mb4',supportBigNumbers:true,
    connectTimeout:10000,multipleStatements:false});
  async function connection() {
    const c=await pool.getConnection();
    try {await c.query("SET SESSION sql_mode='STRICT_TRANS_TABLES,NO_ENGINE_SUBSTITUTION,NO_BACKSLASH_ESCAPES'");return c;}
    catch(error){c.release();throw error;}
  }
  const db={
    organisationAccessEnabled:env.ORGANISATION_ACCESS_ENABLED==='true',
    async query(sql,values=[]) {const c=await connection();try{return (await c.execute(mysqlSql(sql),values))[0];}finally{c.release();}},
    prepare(sql) {
      let values=[];
      const statement={bind(...args){values=args;return statement;},
        async first(){return (await db.query(sql,values))[0]||null;},
        async all(){return {results:await db.query(sql,values)};},
        async run(c){const result=c?(await c.execute(mysqlSql(sql),values))[0]:await db.query(sql,values);return {success:true,meta:{changes:result.affectedRows}};}};
      return statement;
    },
    async readSnapshot(work){
      if(typeof work!=='function')throw new TypeError('Snapshot callback required');
      const c=await connection();
      try{
        await c.query('SET TRANSACTION ISOLATION LEVEL REPEATABLE READ');
        await c.query('START TRANSACTION WITH CONSISTENT SNAPSHOT, READ ONLY');
        const reader={
          async query(sql,values=[]){if(!/^\s*SELECT\b/i.test(sql))throw new Error('Snapshot is read-only');return (await c.execute(mysqlSql(sql),values))[0];},
          prepare(sql){return {bind(...values){return {async all(){return {results:await reader.query(sql,values)};},async first(){return (await reader.query(sql,values))[0]||null;}};},async all(){return {results:await reader.query(sql)};}};}
        };
        const result=await work(reader);
        await c.commit();
        return result;
      }catch(error){await c.rollback();throw error;}finally{c.release();}
    },
    async transaction(work){
      if(typeof work!=='function')throw new TypeError('Transaction callback required');
      const c=await connection();
      try{
        await c.beginTransaction();
        const tx={
          async query(sql,values=[]){return (await c.execute(mysqlSql(sql),values))[0];},
          async first(sql,values=[]){return (await c.execute(mysqlSql(sql),values))[0][0]||null;}
        };
        const result=await work(tx);
        await c.commit();
        return result;
      }catch(error){await c.rollback();throw error;}finally{c.release();}
    },
    async batch(statements){const c=await connection();try{await c.beginTransaction();const results=[];for(const s of statements)results.push(await s.run(c));await c.commit();return results;}catch(e){await c.rollback();throw e;}finally{c.release();}},
    async close(){await pool.end();}
  };
  const schema=await readFile(new URL('./schema.sql',import.meta.url),'utf8');
  for(const statement of schema.split(';').map(s=>s.trim()).filter(Boolean)) await db.query(statement);
  return db;
}
