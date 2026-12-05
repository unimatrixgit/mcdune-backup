import {readFile,writeFile,mkdir,stat,chmod,chown,rename,realpath} from 'node:fs/promises';
import {createHash} from 'node:crypto';
import {resolve} from 'node:path';
import {pathToFileURL} from 'node:url';
import {imperialRaidEnvironment} from '../node/imperial-raid-configuration.mjs';

// Only the feature flag is owned here. Existing credentials, bank accounts,
// balances and world/plugin configuration are never created or modified.
async function main(){
 const args=process.argv.slice(2),source=args.find(a=>a.startsWith('--source='))?.slice(9);
 if(!/^[a-f0-9]{40}$/.test(source||'')||args.some(a=>a!=='--apply'&&!a.startsWith('--source=')))throw Error('Exact reviewed --source commit required');
 const release=await realpath(resolve(new URL('..',import.meta.url).pathname.replace(/^\/([A-Za-z]:\/)/,'$1')));
 if(!release.endsWith('/releases/ci-'+source))throw Error('Run the built helper from the exact immutable reviewed release');
 const envPath='/home/dunerealms/.config/dunerealms.env',old=await readFile(envPath,'utf8'),meta=await stat(envPath);process.loadEnvFile(envPath);
 if(process.env.POSTBANK_ENABLED!=='true'||process.env.WAR_BRIDGE_ENABLED!=='true'||String(process.env.GAME_LINK_SECRET||'').length<32)throw Error('Existing Postbank, war bridge and game authentication must be configured first');
 const candidate=imperialRaidEnvironment(old),sha=s=>createHash('sha256').update(s).digest('hex'),plan={source,changed:candidate!==old,configuration:{IMPERIAL_RAIDS_ENABLED:'true'},financialTransactions:false,environmentBefore:sha(old),environmentAfter:sha(candidate)};
 if(!args.includes('--apply')||candidate===old){console.log(JSON.stringify({applied:false,...plan}));return;}
 const backup=resolve('/root/dunerealms-pillager-configuration-backups',new Date().toISOString().replace(/[:.]/g,'-'));await mkdir(backup,{recursive:true,mode:0o700});
 await writeFile(resolve(backup,'environment.before'),old,{mode:0o600,flag:'wx'});await writeFile(resolve(backup,'plan.json'),JSON.stringify(plan),{mode:0o600,flag:'wx'});
 if(await readFile(envPath,'utf8')!==old)throw Error('Environment changed during review; activation was not applied');
 const temp=envPath+'.pillager-'+process.pid;await writeFile(temp,candidate,{mode:meta.mode&0o777,flag:'wx'});await chown(temp,meta.uid,meta.gid);await chmod(temp,meta.mode&0o777);await rename(temp,envPath);
 console.log(JSON.stringify({applied:true,...plan,backup,restartRequired:true}));
}
if(process.argv[1]&&import.meta.url===pathToFileURL(await realpath(resolve(process.argv[1]))).href)await main();
