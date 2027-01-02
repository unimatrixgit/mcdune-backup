import {companyFixture} from './company-deed-fixture.mjs';
import {createSystemCharacters,initializeSystemCharacters} from '../node/system-characters.mjs';
export async function systemCharacterFixture(){
 const f=await companyFixture();f.db.sqlite.exec("ALTER TABLE site_accounts ADD COLUMN password_salt TEXT;ALTER TABLE site_accounts ADD COLUMN created_at BIGINT;ALTER TABLE site_game_links ADD COLUMN minecraft_name TEXT;ALTER TABLE site_game_links ADD COLUMN linked_at BIGINT;CREATE TABLE site_game_identities(minecraft_uuid TEXT PRIMARY KEY,first_linked_at BIGINT,last_name TEXT);CREATE TABLE account_audit(id TEXT PRIMARY KEY,actor_id TEXT,action TEXT,details TEXT,created_at BIGINT);");
 await initializeSystemCharacters(f.db);return {...f,characters:createSystemCharacters(f.db,f.keys,{authorizeOperator:async a=>a.id===f.people.Owner.id})};
}
