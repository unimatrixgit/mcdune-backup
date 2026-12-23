import {execFileSync} from 'node:child_process';
import {readFileSync,writeFileSync} from 'node:fs';
import {fileURLToPath} from 'node:url';
import path from 'node:path';
export function publicationChanges(repo,base,head='HEAD'){
 if(!/^[a-f0-9]{40}$/i.test(base)||!(/^[a-f0-9]{40}$/i.test(head)||head==='HEAD'))throw Error('Publication comparison requires exact commit IDs.');
 const raw=execFileSync('git',['diff','--name-status','--no-renames','-z',base,head],{cwd:repo,encoding:'utf8'}).split('\0');
 const paths=[],added=[];
 for(let i=0;i<raw.length-1;i+=2){const [status,file]=raw.slice(i,i+2);if(!file)continue;paths.push(file);if(status==='A')added.push(file);}
 return {base,head,paths,added};
}
if(process.argv[1]&&path.resolve(process.argv[1])===fileURLToPath(import.meta.url)){
 const repo=path.resolve(fileURLToPath(new URL('../../',import.meta.url)));
 const result=publicationChanges(repo,process.argv[2],process.argv[3]||'HEAD');
 writeFileSync(new URL('../publication-changes.json',import.meta.url),JSON.stringify(result));
 console.log('Recorded '+result.paths.length+' publication paths.');
}
