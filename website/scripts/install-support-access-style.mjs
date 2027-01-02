import {readFileSync,writeFileSync,copyFileSync,existsSync} from 'node:fs';
import {pathToFileURL} from 'node:url';
export function styleSupportAccess(source){
 if(source.includes('support-access-page'))return source;
 const old="exit('Support administration permission required.');";
 if(!source.includes(old))throw Error('Support access guard did not match; no file changed.');
 const html='<!doctype html><html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>Support access · DuneRealms</title><link rel="stylesheet" href="https://www.dunerealms.com/support-access-error.css"></head><body class="support-access-page"><main><img src="https://www.dunerealms.com/assets/nav-support-v2.webp" alt=""><p>IMPERIAL BUREAU · SUPPORT</p><h1>Administration access required</h1><p>Your central account needs Support Administration access. After a rights update, reopen this workspace to renew your support session.</p><a href="https://cp.dunerealms.com/#bureau/staff-tickets" target="_top">Return to Support Tickets →</a></main></body></html>';
 return source.replace(old,"header('Content-Type: text/html; charset=utf-8');exit('"+html+"');");
}
if(process.argv[1]&&import.meta.url===pathToFileURL(process.argv[1]).href){
 const root=process.argv[2];if(!root)throw Error('Provide the osTicket root.');
 const file=root+'/dune-sso.php',before=readFileSync(file,'utf8'),after=styleSupportAccess(before);
 if(after!==before){if(!existsSync(file+'.before-dune-access-style'))copyFileSync(file,file+'.before-dune-access-style');writeFileSync(file,after);}
 console.log('Support access style verified.');
}
