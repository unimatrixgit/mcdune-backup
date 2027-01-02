import {readFileSync} from 'node:fs';
import {readMenuBadges} from './menu-badges.mjs';
import {createCodexEditions,initializeCodexEditions} from './codex-editions.mjs';
import {randomBytes,randomUUID} from 'node:crypto';
import {mkdir,writeFile,link,unlink,readFile,lstat} from 'node:fs/promises';
import {dirname} from 'node:path';
import {createOrganisationKeys,initializeOrganisationKeys} from './organisation-keys.mjs';

// Separate from deploy secrets and SSO rotation. The key survives release swaps.
export async function persistentOrganisationSecret({secret,path='/home/dunerealms/.config/organisation-keys.key'}={}){
 if(secret){if(!/^[a-f0-9]{64}$/i.test(secret))throw Error('Invalid organisation key encryption secret');return secret;}
 await mkdir(dirname(path),{recursive:true,mode:0o700});
 const temporary=path+'.'+randomUUID()+'.tmp';
 try{
  await writeFile(temporary,randomBytes(32).toString('hex')+'\n',{flag:'wx',mode:0o600});
  try{await link(temporary,path);}catch(error){if(error.code!=='EEXIST')throw error;}
 }finally{await unlink(temporary).catch(error=>{if(error.code!=='ENOENT')throw error;});}
 const info=await lstat(path);
 if(!info.isFile()||info.isSymbolicLink()||(info.mode&0o077)!==0)throw Error('Organisation encryption key must be a private regular file');
 const value=(await readFile(path,'utf8')).trim();
 if(!/^[a-f0-9]{64}$/i.test(value))throw Error('Invalid stored organisation encryption key');
 return value;
}

export async function ensureOriginalKeys(keys,accountId){
 const results=[];
 for(const keyType of ['clan-founding','company-founding'])results.push(await keys.issue({accountId,keyType,scopeId:keys.foundingScope||'original'}));
 return {created:results.filter(r=>r.created).length,existing:results.filter(r=>!r.created).length};
}

export async function grantCurrentAccountKeys(db,keys){
 let cursor='',accounts=0,created=0,existing=0;
 while(true){
  const rows=await db.query("SELECT id FROM site_accounts WHERE id>? AND password_hash NOT LIKE '!%' ORDER BY id LIMIT 200",[cursor]);
  if(!rows.length)break;
  for(const row of rows){const result=await ensureOriginalKeys(keys,row.id);accounts++;created+=result.created;existing+=result.existing;}
  cursor=rows.at(-1).id;
 }
 return {accounts,created,existing};
}

export async function currentCodexEdition(db,settings={}){
 const release=JSON.parse(readFileSync(new URL('../web/release.json',import.meta.url),'utf8'));
 return {stage:settings.CODEX_RELEASE_STAGE||release.stage,version:settings.CODEX_RELEASE_VERSION||(await readMenuBadges(db)).releaseVersion,season:settings.CODEX_SEASON_ID||'S01'};
}
export async function openOrganisationKeyService(db,settings={}){
 await initializeOrganisationKeys(db);await initializeCodexEditions(db);
 const resolveEdition=()=>currentCodexEdition(db,settings);
 const edition=await resolveEdition();const editions=createCodexEditions(db,{edition,resolveEdition});await editions.backfill();
 return createOrganisationKeys(db,{secret:await persistentOrganisationSecret({secret:settings.ORGANISATION_KEY_SECRET,path:settings.ORGANISATION_KEY_FILE}),editions,foundingScope:edition.stage==='beta'?'beta-1':'original'});
}
