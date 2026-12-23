import {clanCPDocument} from './clan-cp-shell.mjs';
export function companyCPReferenceDocument(source){return clanCPDocument(source)
 .replace('<title>DuneRealms · Clan CP</title>','<title>DuneRealms · Company CP Reference</title>')
 .replace('data-cp-mode="clan" class="clan-cp-shell"','data-cp-mode="company" class="clan-cp-shell company-cp-shell"')
 .replace(/<script src="\/v2\/v2\.js(?:\?[^\"]*)?" defer><\/script>/,'<script type="module" src="/v2/cp-v2-company-reference.mjs"></script>')
 .replace('<script type="module" src="/v2/cp-v2-clan-size.mjs"></script>','')
 .replace('</head>','<link rel="stylesheet" href="/v2/cp-v2-company-shell.css"></head>');}
