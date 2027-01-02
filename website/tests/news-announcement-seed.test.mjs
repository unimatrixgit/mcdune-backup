import test from 'node:test';import assert from 'node:assert/strict';
import {LocalD1} from './d1-adapter.mjs';import {initializeNews} from '../node/news.mjs';
test('requested official announcement is public news, idempotent and separate from patchnote releases',async()=>{
 const db=new LocalD1('CREATE TABLE website_post_categories(category_key TEXT PRIMARY KEY,label TEXT,artwork TEXT);CREATE TABLE website_posts(id TEXT PRIMARY KEY,source_key TEXT UNIQUE,category TEXT,title TEXT,body TEXT,status TEXT,author_id TEXT,created_at INT,updated_at INT,published_at INT,version INT);'),actual=Date.now;Date.now=()=>Date.parse('2026-11-18T00:00:00Z');
 try{await initializeNews(db);const count=db.sqlite.prepare('SELECT COUNT(*) n FROM website_posts').get().n;await initializeNews(db);assert.equal(db.sqlite.prepare('SELECT COUNT(*) n FROM website_posts').get().n,count);const row=db.sqlite.prepare("SELECT * FROM website_posts WHERE source_key='announcement:realm-nexus-1011'").get();assert.equal(row.category,'news');assert.equal(row.status,'published');assert.match(row.body,/remain the next integration step/);assert.equal(db.sqlite.prepare("SELECT COUNT(*) n FROM website_posts WHERE source_key='release:1.0.1.1'").get().n,0);
 }finally{Date.now=actual;db.close();}
});
