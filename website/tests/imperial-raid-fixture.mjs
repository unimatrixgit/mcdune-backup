import {randomUUID} from 'node:crypto';
import {BankFixture} from './postbank-fixture.mjs';
import {createOrganisationKeys,initializeOrganisationKeys,STAFF_OFFICE_ACCOUNT_ID} from '../node/organisation-keys.mjs';
import {entityId} from '../node/postbank-authority.mjs';
import {createImperialRaidCommerce,raidRecoveryId} from '../node/imperial-raid-commerce.mjs';
import {initializeImperialRaids,createImperialRaidOrders} from '../node/imperial-raid-orders.mjs';
import {initializePOLProgression} from '../node/progression-pol.mjs';
import {WAR_EXCHANGE_SCHEMA} from '../node/war-exchange.mjs';
import {WAR_CAMPAIGN_SCHEMA} from '../node/war-campaign-store.mjs';
const id=n=>'00000000-0000-4000-8000-'+String(n).padStart(12,'0');
export async function imperialRaidFixture({verifyCampaigns=false}={}){
 const db=new BankFixture(),query=db.query.bind(db);db.query=async(sql,args=[])=>{try{return await query(sql.replace(/\) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4/g,')').replace(/UNIQUE KEY \w+\(/g,'UNIQUE(').replace(/,INDEX \w+\([^)]*\)/g,''),args);}catch(error){if(error.code==='ERR_SQLITE_ERROR'&&error.errcode===2067)error.code='ER_DUP_ENTRY';throw error;}};
 await initializeImperialRaids(db);await initializeOrganisationKeys(db);await initializePOLProgression(db);await db.query("INSERT INTO jarvis_pol_progression_seasons VALUES('S01',0,2000000000,0,25,'active',1)");let now=1000000000;
 if(verifyCampaigns)for(const sql of [...WAR_EXCHANGE_SCHEMA,WAR_CAMPAIGN_SCHEMA])await db.query(sql);
 for(const sql of ['CREATE TABLE site_accounts(id TEXT PRIMARY KEY,username TEXT,role TEXT,password_hash TEXT)','CREATE TABLE site_game_links(user_id TEXT,minecraft_uuid TEXT)','CREATE TABLE site_clans(id TEXT PRIMARY KEY)','CREATE TABLE site_clan_deeds(clan_id TEXT PRIMARY KEY)','CREATE TABLE site_clan_charters(clan_id TEXT PRIMARY KEY,key_id TEXT)','CREATE TABLE site_clan_members(user_id TEXT,clan_id TEXT)','CREATE TABLE site_claim_registry(organisation_kind TEXT,organisation_id TEXT)'])await db.query(sql);
 await db.query("INSERT INTO site_accounts VALUES(?,'synthetic_owner','citizen','synthetic-active-hash')",[id(10)]);await db.query('INSERT INTO site_game_links VALUES(?,?)',[id(10),id(1)]);
 for(const clan of [id(3),id(4)]){await db.query('INSERT INTO site_clans VALUES(?)',[clan]);await db.query('INSERT INTO site_clan_deeds VALUES(?)',[clan]);await db.query('INSERT INTO site_clan_charters VALUES(?,?)',[clan,randomUUID()]);}
 const entity=entityId('clan',id(3));await db.query("INSERT INTO pb_entities VALUES(?,'clan',?,'Synthetic clan',1,0)",[entity,id(3)]);await db.query("INSERT INTO pb_clients VALUES('CL0000000001',?,0)",[entity]);await db.query("INSERT INTO pb_packages VALUES(?,'CL0000000001','pb_connect',0,'synthetic',?,0,'active')",[id(20),id(10)]);
 await db.query("INSERT INTO pb_accounts(id,client_number,package_id,type_code,display_name,balance_minor,created_at) VALUES(1,'CL0000000001',?,'105','Synthetic clan account',10000000,0)",[id(20)]);await db.query("INSERT INTO pb_accounts(id,type_code,display_name,system_key,balance_minor,created_at) VALUES(2,'999','Synthetic Tax treasury','sys_tax_treasury',0,0)");
 const options={war:true,debit:true,protected:false,homeServer:'arrakis',version:1,members:1};
 const keys=createOrganisationKeys(db,{secret:'a'.repeat(64)});
 const readState=async()=>({wars:[],clans:[{id:id(3),name:'Ordering',lifecycle:'active',version:1,ownerUuid:id(1),members:Array.from({length:options.members},(_,i)=>({uuid:i?id(100+i):id(1),name:'Ordering '+i})),claimRevision:1,homeServer:'arrakis',homeBlock:{id:id(30),source:'minecraft',worldUuid:id(7),position:{x:-128,y:80,z:30}}},{id:id(4),name:'Target',lifecycle:'active',version:options.version,ownerUuid:id(9),protected:options.protected,members:Array.from({length:options.members},(_,i)=>({uuid:i?id(200+i):id(9),name:'Target '+i})),claimRevision:1,homeServer:options.homeServer,homeBlock:{id:id(31),source:'minecraft',worldUuid:id(7),position:{x:12,y:80,z:30}}}]});
 const commerce=createImperialRaidCommerce(db,db,keys,{clock:()=>now,verifyStorage:async()=>undefined,verifyCampaigns,warAuthority:async()=>({canManageWar:options.war}),bankAuthority:()=>async()=>({entities:[{id:entity,canPay:options.debit,canView:true}]}),readState});
 await commerce.ready();const service=createImperialRaidOrders(db,{...commerce,clock:()=>now});
 const intent=()=>({server:'arrakis',uuid:id(1),requestId:randomUUID(),orderingClanId:id(3),targetClanId:id(4),sourceAccountId:'1'});
 const accept=async()=>{const i=intent(),r=await service.execute({action:'prepare',...i});const response=await service.execute({action:'accept',server:'arrakis',orderId:r.order.id,eventId:randomUUID(),inputHash:r.order.inputHash,preflightNonce:r.order.preflightNonce,preflight:{...r.order.home,defendersOnline:0,spawnable:true,protected:false,observedAt:now}});return {intent:i,response};};
 const neutral=async p=>service.execute({action:'outcome',server:'arrakis',orderId:p.id,eventId:randomUUID(),outcome:'spawn_failed',startedAt:0,occurredAt:now,activeMillis:0});
 return{db,keys,commerce,readState,service,intent,accept,neutral,options,clock:()=>now,setTime:value=>now=value,close:()=>db.close()};
}
