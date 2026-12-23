export const ELECTIONS=Object.freeze([

 {id:'emperor',kind:'imperial',faction:'imperium',label:'Emperor',chamber:'Imperial Senate',seal:'emperor-v1.png'},
 ...[['atreides','Aerdrecht','house-aerdrecht-v1.png'],['harkonnen','Harkveen','house-harkveen-v1.png'],['corrino','Korenholt','house-korenholt-v1.png'],['ordos','Oordwijk','house-oordwijk-v1.png'],['fremen','Fremen','office-house_leader.png']].map(([faction,name,seal])=>({id:faction,kind:'house',faction,label:'House '+name+' Leader',chamber:'Imperial Senate',seal})),
 {id:'bene',kind:'bene',faction:'veiled_concord',label:'Sisterhood · Mother Superior',organisationName:'The Veiled Concord',challengeable:false,chamber:'Small Council',seal:'veiled-concord-v1.png'},
 {id:'muad_dib',kind:'church',faction:'muad_dib',label:'New Faith · Doci',organisationName:'Church of Muad’Dib',challengeable:false,chamber:'Small Council',seal:'new-faith-v1.png'},
 {id:'guild',kind:'guild',faction:'spacing_guild',label:'Spacing Guild Leader',chamber:'Small Council',seal:'office-landsraad.png'},
 {id:'clan-delegate',kind:'clan_delegate',faction:'clans',label:'Clan Delegate',chamber:'Small Council',seal:'office-house_leader.png'},
 {id:'arrakis',kind:'naib_chair',faction:'arrakis',label:'Council of Naibs Chair',chamber:'Council of Naibs',seal:'office-house_leader.png'}
]);
