import {randomUUID} from 'node:crypto';
import {OrganisationKeyError} from './organisation-keys.mjs';

export async function upgradeOriginalClan(db,keys,user,{code,clanId,version,requestId,confirmed}){
 const uuid=value=>typeof value==='string'&&/^[a-f0-9]{8}(?:-[a-f0-9]{4}){3}-[a-f0-9]{12}$/i.test(value);
 if(confirmed!==true||!uuid(clanId)||!uuid(requestId)||!Number.isSafeInteger(version)||version<1)throw new TypeError('Choose your current Basic clan and confirm the key upgrade.');
 return keys.consume({accountId:user.id,keyType:'clan-founding',code,targetId:clanId,requestId,apply:async(tx,{keyId})=>{
  const clan=await tx.first('SELECT id,owner_id,version FROM site_clans WHERE id=? AND active=1 FOR UPDATE',[clanId]);
  if(!clan||clan.owner_id!==user.id||Number(clan.version)!==version)throw new OrganisationKeyError('Clan ownership or version changed. Refresh before using your key.');
  const member=await tx.first("SELECT m.user_id FROM site_clan_members m JOIN site_game_links l ON l.user_id=m.user_id AND l.minecraft_uuid=m.minecraft_uuid WHERE m.clan_id=? AND m.user_id=? AND m.clan_role='owner'",[clanId,user.id]);
  if(!member)throw new OrganisationKeyError('Current linked clan ownership is required.');
  if(await tx.first('SELECT clan_id FROM site_clan_institutions WHERE clan_id=?',[clanId]))throw new OrganisationKeyError('Protected institutions do not use personal founding rights.');
  if(await tx.first('SELECT clan_id FROM site_clan_charters WHERE clan_id=? FOR UPDATE',[clanId]))throw new OrganisationKeyError('This clan already has an Original or Royal charter.');
  const now=Date.now();
  await tx.query("INSERT INTO site_clan_charters(clan_id,original_account_id,key_id,charter_kind,created_at) VALUES(?,?,?,'original',?)",[clanId,user.id,keyId,now]);
  await tx.query('UPDATE site_clans SET version=version+1,updated_at=? WHERE id=?',[now,clanId]);
  await tx.query('INSERT INTO account_audit(id,actor_id,action,details,created_at) VALUES(?,?,?,?,?)',[randomUUID(),user.id,'clan-key-upgrade',JSON.stringify({clanId,keyId,charter:'original'}),now]);
 }});
}
