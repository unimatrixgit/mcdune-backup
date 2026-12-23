// Faction is read from the currently linked character, not a client variable.
export async function currentFremen(db,accountId,{minecraftUuid=null,lock=false}={}){
 const rows=await db.query("SELECT c.faction FROM site_character_choices c JOIN site_game_links l ON l.user_id=c.user_id AND l.minecraft_uuid=c.minecraft_uuid WHERE c.user_id=?"+(minecraftUuid?' AND LOWER(l.minecraft_uuid)=?':'')+(lock?' FOR UPDATE':''),minecraftUuid?[accountId,minecraftUuid.toLowerCase()]:[accountId]);
 return rows.length===1&&rows[0].faction==='fremen';
}
