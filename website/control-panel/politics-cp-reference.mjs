// Use the same authored shell and layout as User/Dev CP. Only the palette,
// political navigation and public-page chrome differ on this surface.
export function politicsCPReferenceDocument(source){
 return source.replace('<title>DuneRealms · Account Centre</title>','<title>DuneRealms · Politics CP Reference</title>')
  .replace(/<header class="dune-site-header">[\s\S]*?<\/header>/,'')
  .replace(/<footer class="site-footer">[\s\S]*?<\/footer>/,'')
  .replace(/<script src="https:\/\/www\.dunerealms\.com\/portal-navigation\.js" defer><\/script>/,'')
  .replace(/<link rel="stylesheet" href="https:\/\/www\.dunerealms\.com\/portal-navigation\.css">/,'')
  .replace('<body>','<body class="politics-cp-shell" data-cp-mode="politics">')
  .replace('<strong>✦ DuneRealms</strong>','<strong>✦ Political CP</strong>')
  .replace('CONTROL PANEL V2<small>Your imperial workspace</small>','IMPERIAL SENATE · SMALL COUNCIL<small>Four-week terms · Elections &amp; Offices</small>')
  .replace('class="portals" aria-label="Workspace portals"','class="portals" hidden aria-hidden="true"')
  .replace('aria-controls="sidebar"','aria-controls="sidebar sidebar-right"')
  .replace(/<script src="\/v2\/v2\.js(?:\?[^\"]*)?" defer><\/script>/,'<script type="module" src="/v2/cp-v2-politics-reference.mjs"></script>')
  .replace('</head>','<link rel="stylesheet" href="/v2/cp-v2-politics-shell.css"></head>');
}
