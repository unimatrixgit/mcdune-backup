import test from 'node:test';import assert from 'node:assert/strict';import {LocalD1} from './d1-adapter.mjs';
import {dynasticAddress} from '../control-panel/public/dynastic-address.mjs';import {memberHoldings} from '../node/member-holdings.mjs';
test('ceremonial addresses use character names while usernames and empty appointments remain separate',()=>{
 const clan={name:'Unimatrix-Artreides'},titles={owner:'Duke / Duchess',heir:'Ducal Heir'};
 assert.equal(dynasticAddress({username:'unimatrix999',characterName:'Thomas-Alexander'},clan,titles),'Duke Thomas-Alexander of Unimatrix-Artreides');
 assert.equal(dynasticAddress({username:'mr_blueray',characterName:'Blue'},clan,titles,'heir'),'Ducal Heir Blue of Unimatrix-Artreides');
 assert.equal(dynasticAddress({username:'Partner'}, {name:'House Veyr'},titles,'consort'),'Consort Partner of Veyr');assert.equal(dynasticAddress(null,clan,titles),'Not appointed');
});
test('public holdings distinguish clan leadership, dynastic appointment and company ownership records',async()=>{
 const db=new LocalD1('CREATE TABLE site_clans(id TEXT,name TEXT,tag TEXT,home_world TEXT,owner_id TEXT,active INT,name_key TEXT);CREATE TABLE site_clan_deeds(clan_id TEXT,parent_clan_id TEXT,heir_account_id TEXT,heir_joined_at INT,consort_account_id TEXT,consort_joined_at INT);CREATE TABLE site_clan_charters(clan_id TEXT,charter_kind TEXT);CREATE TABLE site_clan_institutions(clan_id TEXT,institution_key TEXT);CREATE TABLE site_clan_members(user_id TEXT,clan_id TEXT,joined_at INT,minecraft_uuid TEXT);CREATE TABLE site_game_links(user_id TEXT,minecraft_uuid TEXT);CREATE TABLE corrino_companies(id TEXT,name TEXT,slug TEXT,founded_by TEXT,status TEXT,ceo_account_id TEXT);CREATE TABLE corrino_share_classes(id TEXT,company_id TEXT,issued_shares INT);CREATE TABLE corrino_share_positions(share_class_id TEXT,account_id TEXT,quantity INT);');
 try{db.sqlite.exec("INSERT INTO site_clans VALUES('root','Unimatrix-Artreides','UART','kaladam','owner',1,'a'),('child','Desert Outpost','DUNE','arrakduin','heir',1,'b');INSERT INTO site_clan_deeds VALUES('root',NULL,'heir',1,'partner',1),('child','root',NULL,NULL,NULL,NULL);INSERT INTO site_clan_charters VALUES('root','royal');INSERT INTO site_clan_members VALUES('owner','root',1,'owner-mc'),('heir','child',1,'heir-mc'),('partner','root',1,'partner-mc');INSERT INTO site_game_links VALUES('owner','owner-mc'),('heir','heir-mc'),('partner','partner-mc');INSERT INTO corrino_companies VALUES('founding','Founding Company','founding','owner','active',NULL),('ceo','CEO Company','ceo','someone','active','owner'),('shares','Shares Company','shares','someone','active',NULL),('past','Past Founder','past','owner','active',NULL);INSERT INTO corrino_share_classes VALUES('shareclass','shares',100),('pastclass','past',100);INSERT INTO corrino_share_positions VALUES('shareclass','owner',10),('pastclass','someone',100);");
 const owner=await memberHoldings(db,{id:'owner',username:'unimatrix999',display_name:'Thomas-Alexander'});assert.equal(owner.address,'Duke Thomas-Alexander of Unimatrix-Artreides');assert.equal(owner.clans.length,1);assert.equal(owner.subhouses.length,1);assert.deepEqual(owner.companies.map(c=>c.id),['founding','shares']);assert.equal(owner.companies[1].basis,'Shareholder');assert(!JSON.stringify(owner).includes('balance'));
 const heir=await memberHoldings(db,{id:'heir',username:'mr_blueray',display_name:'Blue'});assert.equal(heir.address,'Ducal Heir Blue of Unimatrix-Artreides');assert.equal(heir.clans[0].id,'child');
 db.sqlite.exec("UPDATE site_clan_members SET joined_at=2 WHERE user_id='heir'");assert.equal((await memberHoldings(db,{id:'heir',username:'mr_blueray',display_name:'Blue'})).appointments.some(a=>a.role==='heir'),false);
 db.sqlite.exec("CREATE TABLE site_company_deeds(company_id TEXT,owner_account_id TEXT,charter_kind TEXT);CREATE TABLE site_company_relations(company_id TEXT,parent_company_id TEXT);INSERT INTO site_company_deeds VALUES('founding','owner','original');INSERT INTO site_company_relations VALUES('ceo','founding');");db.companyDeedsEnabled=true;
 const updated=await memberHoldings(db,{id:'owner',username:'unimatrix999',display_name:'Thomas-Alexander'});assert(updated.deeds.some(d=>d.entityKind==='company'&&d.id==='founding'&&d.kind==='original'&&d.url==='https://www.dunerealms.com/companies/founding'));assert(updated.subhouses.some(d=>d.entityKind==='company'&&d.id==='ceo'));assert(updated.subhouses.some(d=>d.id==='child'));
 }finally{db.close();}
});

test('current political deed and historical recognition remain independent',()=>{
 const titles={owner:'Duke / Duchess'},clan={name:'Unimatrix-Artreides'},person={characterName:'Thomas-Aleksander',politicalIdentity:{poldeeds:{status:'available',records:[{office:'emperor'}]},register:{status:'available',recognitions:[]}}};
 assert.equal(dynasticAddress(person,clan,titles),'Padishah Emperor Thomas-Aleksander of Unimatrix-Artreides');
 person.politicalIdentity.register.recognitions=[{office:'emperor',title:'Ter Electus'}];assert.match(dynasticAddress(person,clan,titles),/ · Ter Electus$/);
 person.politicalIdentity.poldeeds.records=[];assert.equal(dynasticAddress(person,clan,titles),'Duke Thomas-Aleksander of Unimatrix-Artreides · Ter Electus');
});
test('specialist titles follow all seven traditions',async()=>{
 const {clanTitles}=await import('../control-panel/public/clan-titles.mjs');
 for(const [home,arms] of [['kaladam','Master-at-Arms'],['giedermark','Arms Overseer'],['kaiterhof','Master of the Guard'],['sigmadraken_iv','Arsenal Director'],['arrakduin','Warleader']])assert.equal(clanTitles({home_world:home}).arms,arms);
 assert.equal(clanTitles({institution:'spacing_guild',charterKind:'royal'}).heir,'Guildmaster-Designate');assert.equal(clanTitles({institution:'veiled_concord',charterKind:'royal'}).arms,'Weapons Master');
});

test('ceremonial names replace underscores without changing account identity',()=>{const person={username:'mr_blueray'};assert.equal(dynasticAddress(person,{name:'Unimatrix-Artreides'},{heir:'Ducal Heir'},'heir'),'Ducal Heir mr blueray of Unimatrix-Artreides');assert.equal(person.username,'mr_blueray');});
