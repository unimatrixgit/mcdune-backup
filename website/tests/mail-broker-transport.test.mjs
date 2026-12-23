import test from 'node:test';
import assert from 'node:assert/strict';
import {mkdtempSync,writeFileSync,rmSync} from 'node:fs';
import {tmpdir} from 'node:os';
import {join} from 'node:path';
import {mailBrokerCommand} from '../node/mail-broker-transport.mjs';

function configured(config,check){
 const directory=mkdtempSync(join(tmpdir(),'dune-mail-transport-'));
 const file=join(directory,'settings.json');
 try{writeFileSync(file,JSON.stringify(config));check(()=>mailBrokerCommand({file}));}
 finally{rmSync(directory,{recursive:true,force:true});}
}
test('local mail uses only the narrowly allowed local broker command',()=>{
 configured({version:1,transport:{mode:'local',local:{command:'/usr/local/sbin/dune-mail-broker',sudo:true}}},read=>{
  assert.deepEqual(read(),{command:'/usr/bin/sudo',args:['-n','/usr/local/sbin/dune-mail-broker']});
 });
});
test('SSH rollback uses configured addresses and pinned host keys',()=>{
 configured({version:1,transport:{mode:'ssh',ssh:{host:'broker@mail.example.invalid',identityFile:'/private/key',knownHostsFile:'/private/known-hosts'}}},read=>{
  const result=read();assert.equal(result.command,'/usr/bin/ssh');
  assert.equal(result.args.at(-1),'broker@mail.example.invalid');
  assert.ok(result.args.includes('StrictHostKeyChecking=yes'));
  assert.ok(result.args.includes('UserKnownHostsFile=/private/known-hosts'));
 });
});
test('invalid transport settings fail closed without silently using another server',()=>{
 for(const config of [
  {version:2,transport:{mode:'local'}},
  {version:1,transport:{mode:'other'}},
  {version:1,transport:{mode:'local',local:{command:'relative-command'}}},
  {version:1,transport:{mode:'ssh',ssh:{host:'-oProxyCommand=bad',identityFile:'/key',knownHostsFile:'/known'}}}
 ])configured(config,read=>assert.throws(read));
});
