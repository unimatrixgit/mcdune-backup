import test from 'node:test';
import assert from 'node:assert/strict';
import {readFileSync} from 'node:fs';
import {DatabaseSync} from 'node:sqlite';
const source=readFileSync(new URL('../node/honours.mjs',import.meta.url),'utf8');
const match=source.match(/export const CRYSKNIFE_GRANT_SQL="([^"\n]+)";/);
assert.ok(match,'Grant SQL must be exported from production module');
const sql=match[1];
function fixture(){
 const db=new DatabaseSync(':memory:');
 db.exec(`CREATE TABLE site_accounts(id TEXT PRIMARY KEY,username TEXT,role TEXT,password_hash TEXT);
 CREATE TABLE cp_account_ranks(user_id TEXT,rank_key TEXT,PRIMARY KEY(user_id,rank_key));`);
 for(const [id,name,role] of [['f','unimatrix','user'],['g','grmacken','user'],['r','mr_blueray','user'],['t','target','user'],['s','staff','staff']])db.prepare('INSERT INTO site_accounts VALUES(?,?,?,?)').run(id,name,role,'hash');
 db.prepare('INSERT INTO cp_account_ranks VALUES(?,?)').run('r','crysknife');
 return db;
}
test('founder without membership may grant',()=>{const db=fixture();assert.equal(db.prepare(sql).run('t','f','f').changes,1);assert.equal(db.prepare('SELECT rank_key FROM cp_account_ranks WHERE user_id=?').get('t').rank_key,'crysknife');db.close();});
test('existing recipient may grant',()=>{const db=fixture();assert.equal(db.prepare(sql).run('t','r','r').changes,1);db.close();});
test('non-recipient staff cannot grant',()=>{const db=fixture();assert.equal(db.prepare(sql).run('t','s','s').changes,0);db.close();});
test('self-grant is rejected even for founder',()=>{const db=fixture();assert.equal(db.prepare(sql).run('f','f','f').changes,0);db.close();});
test('duplicate award cannot be inserted',()=>{const db=fixture();assert.equal(db.prepare(sql).run('t','f','f').changes,1);assert.equal(db.prepare(sql).run('t','g','g').changes,0);db.close();});
test('revoked issuer membership cannot grant',()=>{const db=fixture();db.prepare('DELETE FROM cp_account_ranks WHERE user_id=?').run('r');assert.equal(db.prepare(sql).run('t','r','r').changes,0);db.close();});

test('award and audit persist together in one transaction',()=>{
 const db=fixture();db.exec('CREATE TABLE account_audit(id TEXT PRIMARY KEY,actor_id TEXT,action TEXT,details TEXT,created_at INTEGER)');
 db.exec('BEGIN');try{assert.equal(db.prepare(sql).run('t','f','f').changes,1);db.prepare('INSERT INTO account_audit VALUES(?,?,?,?,?)').run('audit-1','f','crysknife-awarded','t',1);db.exec('COMMIT');}catch(e){db.exec('ROLLBACK');throw e;}
 assert.equal(db.prepare('SELECT COUNT(*) AS n FROM cp_account_ranks WHERE user_id=?').get('t').n,1);
 assert.equal(db.prepare('SELECT COUNT(*) AS n FROM account_audit WHERE actor_id=?').get('f').n,1);db.close();
});
test('failed audit rolls back grant in same transaction',()=>{
 const db=fixture();db.exec("CREATE TABLE account_audit(id TEXT PRIMARY KEY,actor_id TEXT,action TEXT,details TEXT,created_at INTEGER, CHECK(action<>'crysknife-awarded'))");
 db.exec('BEGIN');try{db.prepare(sql).run('t','f','f');db.prepare('INSERT INTO account_audit VALUES(?,?,?,?,?)').run('audit-1','f','crysknife-awarded','t',1);db.exec('COMMIT');}catch{db.exec('ROLLBACK');}
 assert.equal(db.prepare('SELECT COUNT(*) AS n FROM cp_account_ranks WHERE user_id=?').get('t').n,0);db.close();
});
