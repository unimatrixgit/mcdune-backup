import {randomUUID} from 'node:crypto';
import {LocalD1} from './d1-adapter.mjs';import {BankFixture} from './postbank-fixture.mjs';import {initializeClans,createClans} from '../control-panel/clans.mjs';
import {JARVIS_LISTING_SCHEMA,createJarvisListings} from '../node/jarvis-listings.mjs';import {createJarvisClanRequests,closeFilledJarvisListings} from '../node/jarvis-clan-requests.mjs';
export async function jarvisRequestFixture(){
 const db=new LocalD1("CREATE TABLE site_accounts(id TEXT PRIMARY KEY,username TEXT,display_name TEXT,role TEXT,password_hash TEXT DEFAULT 'hash');CREATE TABLE site_game_links(user_id TEXT,minecraft_uuid TEXT);CREATE TABLE account_audit(id TEXT,actor_id TEXT,action TEXT,details TEXT,created_at INT);");await initializeClans(db,{mysql:false});
 const bank=new BankFixture();for(const sql of JARVIS_LISTING_SCHEMA)await bank.query(sql.replace(/ ENGINE=InnoDB DEFAULT CHARSET=utf8mb4/g,'').replace(/,INDEX \w+\([^)]*\)/g,'').replace(/UNIQUE KEY \w+\(/g,'UNIQUE('));
 const clanId=randomUUID(),people=Object.fromEntries(['Owner','Alpha','Beta'].map(name=>[name,{id:randomUUID(),username:name,role:'player'}]));
 for(const person of Object.values(people)){db.sqlite.prepare('INSERT INTO site_accounts(id,username,role) VALUES(?,?,?)').run(person.id,person.username,person.role);db.sqlite.prepare('INSERT INTO site_game_links VALUES(?,?)').run(person.id,'mc-'+person.id);}
 db.sqlite.prepare("INSERT INTO site_clans(id,name,name_key,tag,description,owner_id,created_at,updated_at) VALUES(?,'Test House','test house','TEST','Intro',?,1,1)").run(clanId,people.Owner.id);db.sqlite.prepare("INSERT INTO site_clan_members VALUES(?,?,?,'owner',1)").run(people.Owner.id,'mc-'+people.Owner.id,clanId);
 const service=createJarvisListings(bank,{authority:async()=>({canPublish:true,charterKind:'basic',name:'Test House',recruitment:{recruitmentOpen:true,unitPriceMinor:0,availablePlaces:4}}),reserveFee:async()=>{throw Error('Free advertisement must not charge');},edition:async()=>({stage:'alpha',version:'1.0.1.1',season:'S01'})});
 const {listing}=await service.publish(people.Owner,{kind:'clan',organisationId:clanId,requestId:randomUUID(),title:'A place in our House',message:'Join us',expectedPriceMinor:0,confirmed:true});
 const integration=createJarvisClanRequests(db,bank);integration.afterReview=()=>closeFilledJarvisListings(db,bank);
 const post=async(name,body)=>{const version=db.sqlite.prepare('SELECT version FROM site_clans WHERE id=?').get(clanId).version;return createClans(db,{authenticate:async()=>people[name],access:async()=>({nodes:['web.menu.game']}),requestIntegration:integration})(new Request('https://cp.dunerealms.com/api/clans',{method:'POST',headers:{origin:'https://cp.dunerealms.com','Content-Type':'application/json'},body:JSON.stringify({clanId,version,...body})}));};
 return{db,bank,people,clanId,listing,post,close(){db.close();bank.close();}};
}
