// Public labels are separate from persistent game IDs and feed contracts.
window.realmNames=(()=>{
  const pairs=[
    ["Project Dune","dunerealms.com"],
    ["DuneRealms","dunerealms.com"],
    ["Vaerkring Routekeepers","Guild Navigators"],
    ["Vaerkring Routekeeper","Guild Navigator"],
    ["Vaerkring Navigator","Guild Navigator"],
    ["Aerdrecht","Atreides"],
    ["Harkveen","Harkonnen"],
    ["Korenholt","Corrino"],
    ["Oordwijk","Ordos"],
    ["Vrijduin","Fremen"],
    ["Vaerkring","Spacing Guild"],
    ["Routekeepers","Navigators"],
    ["Routekeeper","Navigator"],
    ["Koopkring","CHOAM"],
    ["Dunemarks","Solaris"],
    ["Dunemark","Solaris"],
    ["Specerhuis","Steward of Dune"],
    ["Welvaart House","House of Water"],
    ["Arrakduin","Arrakis"],
    ["Kaladam","Caladan"],
    ["Giedermark","Giedi Prime"],
    ["Kaiterhof","Kaitain"],
    ["Sigmadraken IV","Sigma Draconis IV"],
    ["Reclaimer suits","Stillsuits"],
    ["Reclaimer suit","Stillsuit"],
    ["Rockhavens","Sietches"],
    ["Rockhaven","Sietch"],
    ["Dune Maw","Shai-Hulud"],
    ["Artreides","Atreides"],
    ["Harkonen","Harkonnen"],
    ["Corinno","Corrino"],
    ["Corino","Corrino"],
    ["Guidi Prime","Giedi Prime"],
    ["Salusa Secunda","Salusa Secundus"],
    ["Serevan","Arrakis"],
    ["Pelareth","Caladan"],
    ["Varkesh","Giedi Prime"],
    ["Orivane","Kaitain"],
    ["Nivareth","Sigma Draconis IV"]
  ];
  const rules=pairs.map(([from,to])=>[new RegExp('\\b'+from+'\\b'+(from==='DuneRealms'?'(?!\\.com)':''),'gi'),to]);
  const text=value=>rules.reduce((s,[re,to])=>s.replace(re,to),String(value??''));
  const material=value=>text(String(value).replaceAll('_',' ')).replace(/^fremen\b/i,'Fremen').replace(/spice (?:melange|spice)/gi,'spice');
  return {text,material};
})();
