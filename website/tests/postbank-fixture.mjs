import {DatabaseSync} from 'node:sqlite';import {readFileSync} from 'node:fs';
export class BankFixture{
 constructor(){this.sqlite=new DatabaseSync(':memory:');this.sqlite.exec('PRAGMA foreign_keys=ON');let schema=readFileSync(new URL('../node/postbank-schema.sql',import.meta.url),'utf8').replace(/BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY/g,'INTEGER PRIMARY KEY AUTOINCREMENT').replace(/UNIQUE KEY \w+\(/g,'UNIQUE(').replace(/\) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4/g,')');this.sqlite.exec(schema);this.serial=Promise.resolve();}
 async query(sql,args=[]){sql=sql.replace(/ FOR (?:UPDATE|SHARE)/g,'').replace(/ON DUPLICATE KEY UPDATE ([\s\S]+)$/,(all,updates)=>'ON CONFLICT DO UPDATE SET '+updates.replace(/VALUES\((\w+)\)/g,'excluded.$1'));const s=this.sqlite.prepare(sql);if(/^\s*(SELECT|WITH)/i.test(sql))return s.all(...args);const r=s.run(...args);return{insertId:Number(r.lastInsertRowid),affectedRows:Number(r.changes)};}
 async first(sql,args=[]){return(await this.query(sql,args))[0]||null;}
 async transaction(fn){const before=this.serial;let release;this.serial=new Promise(r=>{release=r;});await before;this.sqlite.exec('BEGIN');try{const v=await fn({query:this.query.bind(this),first:this.first.bind(this)});this.sqlite.exec('COMMIT');return v;}catch(error){this.sqlite.exec('ROLLBACK');throw error;}finally{release();}}
 close(){this.sqlite.close();}
}
