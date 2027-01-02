import test from 'node:test';
import assert from 'node:assert/strict';
import {execFileSync} from 'node:child_process';
import {mkdtempSync,writeFileSync,rmSync} from 'node:fs';
import {tmpdir} from 'node:os';
import path from 'node:path';
import {publicationChanges} from '../scripts/publication-changes.mjs';
test('Publication comparison uses committed changes, including additions and filenames with spaces',()=>{
 const repo=mkdtempSync(path.join(tmpdir(),'dune-push-'));
 const git=(...args)=>execFileSync('git',args,{cwd:repo,encoding:'utf8',stdio:['ignore','pipe','pipe']}).trim();
 try{
  git('init');git('config','user.name','Publication test');git('config','user.email','test@example.invalid');
  writeFileSync(path.join(repo,'existing.txt'),'before');git('add','.');git('commit','-m','base');const base=git('rev-parse','HEAD');
  writeFileSync(path.join(repo,'existing.txt'),'after');writeFileSync(path.join(repo,'new page.html'),'new');git('add','.');git('commit','-m','published');const head=git('rev-parse','HEAD');
  writeFileSync(path.join(repo,'unpublished.txt'),'not published');
  const change=publicationChanges(repo,base,head);
  assert.deepEqual(change.paths,['existing.txt','new page.html']);assert.deepEqual(change.added,['new page.html']);
  assert.deepEqual(publicationChanges(repo,head,head).paths,[]);
  assert.throws(()=>publicationChanges(repo,'HEAD~1'),/exact commit/);
 }finally{rmSync(repo,{recursive:true,force:true});}
});
