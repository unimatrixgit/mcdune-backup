import {clanCPDocument} from './clan-cp-shell.mjs';
export function politicsCPDocument(source){return clanCPDocument(source)
 .replace('<title>DuneRealms · Clan CP</title>','<title>DuneRealms · Political CP</title>')
 .replace('data-cp-mode="clan" class="clan-cp-shell"','data-cp-mode="politics" class="clan-cp-shell politics-cp-shell"')
 .replace(/<script src="\/v2\/v2\.js(?:\?[^\"]*)?" defer><\/script>/,'<script type="module" src="/v2/cp-v2-politics-shell.mjs"></script>')
 .replace('<script type="module" src="/v2/cp-v2-clan-size.mjs"></script>','')
 .replace('</head>','<link rel="stylesheet" href="/v2/cp-v2-politics-shell.css"><link rel="stylesheet" href="/v2/cp-v2-organisation-shell.css"></head>');}
