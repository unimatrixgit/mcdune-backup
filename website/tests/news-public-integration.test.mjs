import test from 'node:test';
import assert from 'node:assert/strict';
import {createApplication} from '../node/server.mjs';
import {LocalD1} from './d1-adapter.mjs';
import {NODES,DEFAULT_RANKS} from '../node/permissions.mjs';
import {publicNewsExcerpt} from '../node/news.mjs';
const id='00000000-0000-4000-8000-000000000001';
function fixture(){
 const db=new LocalD1(`CREATE TABLE website_posts(id TEXT PRIMARY KEY,source_key TEXT UNIQUE,title TEXT,body TEXT,category TEXT,status TEXT,published_at INTEGER,author_id TEXT);CREATE TABLE website_post_categories(category_key TEXT,label TEXT,artwork TEXT);CREATE TABLE site_accounts(id TEXT,display_name TEXT,username TEXT);`);
 db.sqlite.exec(`INSERT INTO website_post_categories VALUES('news','NEWS','assets/news-news.png');INSERT INTO site_accounts VALUES('author','Original author','author');`);
 const insert=db.sqlite.prepare('INSERT INTO website_posts(id,title,body,category,status,published_at,author_id) VALUES(?,?,?,?,?,?,?)');
 insert.run(id,'Existing published article','The original article body.','news','published',Date.now()-1000,'author');
 insert.run('00000000-0000-4000-8000-000000000002','Private draft','Unpublished private content.','news','draft',Date.now()-1000,'author');
 insert.run('00000000-0000-4000-8000-000000000003','Future article','Not public yet.','news','published',Date.now()+86400000,'author');
 return {db,app:createApplication(db,{PUBLIC_ORIGIN:'https://www.dunerealms.com'})};
}
test('public news reaches editorial records instead of the old Discord feed',async()=>{const{db,app}=fixture();try{const response=await app(new Request('https://www.dunerealms.com/api/news?page=1'));assert.equal(response.status,200);const data=await response.json();assert.equal(data.posts.length,1);assert.equal(data.posts[0].id,id);assert.equal(data.posts[0].author_name,'Original author');assert.equal(data.total,1);assert.equal(data.status,undefined);}finally{db.close();}});
test('public article details preserve content and do not expose drafts',async()=>{const{db,app}=fixture();try{const detail=await(await app(new Request('https://www.dunerealms.com/api/news/'+id))).json();assert.equal(detail.post.body,'The original article body.');assert.equal((await app(new Request('https://www.dunerealms.com/api/news/00000000-0000-4000-8000-000000000002'))).status,404);assert.equal((await app(new Request('https://www.dunerealms.com/api/news?page=0'))).status,400);assert.equal((await app(new Request('https://www.dunerealms.com/api/news',{method:'POST'}))).status,405);}finally{db.close();}});
test('news read and publication permissions are registered without granting ordinary users',()=>{for(const node of ['web.posts.view','web.posts.edit','web.posts.publish'])assert.ok(Object.hasOwn(NODES,node));const user=DEFAULT_RANKS.find(r=>r.key==='user');assert.ok(!user.nodes.some(node=>node.startsWith('web.posts.')));});
test('portal excerpts omit image markup while keeping article text and link labels',()=>{assert.equal(publicNewsExcerpt('![Seal](https://example.com/seal.png)\n\n## Our **community**\nRead [the article](https://example.com).'),'Our community Read the article.');assert.equal(publicNewsExcerpt('x'.repeat(1000)).length,220);});

test('canonical Discord article links reach published HTML, old titles redirect, drafts stay private',async()=>{const {db,app}=fixture();try{db.sqlite.exec('ALTER TABLE website_posts ADD COLUMN updated_at INTEGER');const path='/news/existing-published-article-'+id;const response=await app(new Request('https://www.dunerealms.com'+path));assert.equal(response.status,200);assert.match(await response.text(),/The original article body/);const old=await app(new Request('https://www.dunerealms.com/news/old-title-'+id));assert.equal(old.status,301);assert.equal(old.headers.get('location'),'https://www.dunerealms.com'+path);assert.equal((await app(new Request('https://www.dunerealms.com/news/private-draft-00000000-0000-4000-8000-000000000002'))).status,404);}finally{db.close();}});

test('the Beta launch article uses approved artwork without changing other editorial artwork',async()=>{const{db,app}=fixture();try{db.sqlite.prepare('UPDATE website_posts SET source_key=? WHERE id=?').run('announcement:beta-1-0-0-0',id);const detail=await(await app(new Request('https://www.dunerealms.com/api/news/'+id))).json();assert.equal(detail.post.artwork,'assets/happy-beta-launch.png');const list=await(await app(new Request('https://www.dunerealms.com/api/news'))).json();assert.equal(list.posts[0].artwork,'assets/happy-beta-launch.png');}finally{db.close();}});