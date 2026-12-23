import {clanCPDocument} from './clan-cp-shell.mjs';
export function jarvisApplicationDocument(source){return clanCPDocument(source)
 .replace('class="clan-cp-shell"','class="clan-cp-shell jarvis-standalone-shell"')
 .replace('</head>','<link rel="stylesheet" href="/v2/cp-v2-jarvis.css"></head>')
 .replace('<title>DuneRealms · Clan CP</title>','<title>DuneRealms · Recruitment Application</title>')
 .replace(/<script src="\/v2\/v2\.js(?:\?[^\"]*)?" defer><\/script>/,'<script type="module" src="/v2/cp-v2-jarvis-application.mjs"></script>')
 .replace('<script type="module" src="/v2/cp-v2-clan-size.mjs"></script>','');}
