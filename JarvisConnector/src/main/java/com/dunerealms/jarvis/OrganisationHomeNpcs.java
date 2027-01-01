package com.dunerealms.jarvis;

import com.google.gson.*;
import java.io.File;
import java.util.*;
import org.bukkit.*;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.*;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;

/** Native projection of the existing, centrally confirmed clan/company Home Block. */
final class OrganisationHomeNpcs {
 static final NamespacedKey KEY=new NamespacedKey("dunerealms","organisation_home_npc");
 private final File file;private final YamlConfiguration ledger;private final JavaPlugin plugin;
 OrganisationHomeNpcs(JavaPlugin plugin){this.plugin=plugin;com.dunerealms.npc.CitizensBridge.start(plugin,KEY);file=new File(plugin.getDataFolder(),"home-npc-projection.yml");ledger=YamlConfiguration.loadConfiguration(file);}
 private static String key(String kind,String id){return kind+":"+UUID.fromString(id);}
 private static String path(String key){return key.replace(':','.');}
 private Location saved(String id){String p=path(id);String world=ledger.getString(p+".world");if(world==null)return null;World w=Bukkit.getWorld(UUID.fromString(world));return w==null?null:new Location(w,ledger.getDouble(p+".x"),ledger.getDouble(p+".y"),ledger.getDouble(p+".z"));}
 private LivingEntity find(String id,Location fallback){Location old=saved(id);if(old!=null)old.getChunk().load();String stored=ledger.getString(path(id)+".entity");if(stored!=null){Entity e=com.dunerealms.npc.CitizensBridge.resolve(UUID.fromString(stored));if(e instanceof LivingEntity living&&living.isValid()&&id.equals(e.getPersistentDataContainer().get(KEY,PersistentDataType.STRING)))return living;}if(fallback!=null){fallback.getChunk().load();return fallback.getWorld().getEntitiesByClass(LivingEntity.class).stream().filter(e->e.isValid()&&id.equals(e.getPersistentDataContainer().get(KEY,PersistentDataType.STRING))).findFirst().orElse(null);}return null;}
 private static boolean safe(Location at,Location home){return at.getBlockX()>>4==home.getBlockX()>>4&&at.getBlockZ()>>4==home.getBlockZ()>>4&&at.getBlock().isPassable()&&at.clone().add(0,1,0).getBlock().isPassable()&&at.clone().add(0,-1,0).getBlock().getType().isSolid();}
 private static Location stand(Location home){for(int y:new int[]{0,1})for(int[] delta:new int[][]{{1,0},{-1,0},{0,1},{0,-1},{2,0},{0,2},{0,0}}){Location pos=home.clone().add(delta[0],y,delta[1]);if(safe(pos,home))return pos;}return null;}
 private void configure(LivingEntity e,String id,String name){e.setInvulnerable(true);e.setPersistent(true);e.setRemoveWhenFarAway(false);e.setSilent(true);e.setCollidable(false);e.getPersistentDataContainer().set(KEY,PersistentDataType.STRING,id);if(e instanceof Player){com.dunerealms.npc.CitizensBridge.rename(e,"§6◇ "+name);return;}if(e instanceof Mob m)m.setAI(false);e.customName(Component.text("◇ "+name,NamedTextColor.GOLD));e.setCustomNameVisible(true);e.getPersistentDataContainer().set(KEY,PersistentDataType.STRING,id);}
 private void project(String id,JsonObject row,Location home)throws Exception{String p=path(id),authority=home.getWorld().getUID()+":"+home.getBlockX()+":"+home.getBlockY()+":"+home.getBlockZ();LivingEntity npc=find(id,home);String previous=ledger.getString(p+".home");String name=row.has("name")?row.get("name").getAsString():"Organisation";
  if(npc==null||!authority.equals(previous)){Location target=stand(home);if(target==null)throw new IllegalStateException("No safe standing space beside Home Block for "+id);if(npc==null){if(!com.dunerealms.npc.CitizensBridge.ready())throw new IllegalStateException("Citizens is not ready for Home NPC "+id);if(com.dunerealms.npc.CitizensBridge.exists(plugin,home.getWorld(),KEY,id))throw new IllegalStateException("Home NPC still loading for "+id);npc=com.dunerealms.npc.CitizensBridge.spawnContact(plugin,target,"§6◇ "+name,KEY,id,true);if(npc==null)throw new IllegalStateException("Home NPC spawn was blocked for "+id);}else if(!com.dunerealms.npc.CitizensBridge.teleport(npc,target))throw new IllegalStateException("Home NPC relocation pending for "+id);}
  if(!npc.isValid())throw new IllegalStateException("Home NPC spawn was blocked for "+id);configure(npc,id,name);Location at=npc.getLocation();ledger.set(p+".home",authority);ledger.set(p+".entity",com.dunerealms.npc.CitizensBridge.identity(npc).toString());ledger.set(p+".world",at.getWorld().getUID().toString());ledger.set(p+".x",at.getX());ledger.set(p+".y",at.getY());ledger.set(p+".z",at.getZ());
 }
 private static Location home(JsonObject r){if(!r.has("homeBlock")||r.get("homeBlock").isJsonNull())return null;var h=r.getAsJsonObject("homeBlock");if(!"minecraft".equals(h.get("source").getAsString()))return null;World w=Bukkit.getWorld(UUID.fromString(h.get("worldUuid").getAsString()));if(w==null)return null;var p=h.getAsJsonObject("position");return new Location(w,p.get("x").getAsDouble()+.5,p.get("y").getAsDouble(),p.get("z").getAsDouble()+.5);}
 private void desired(JsonArray rows,String kind,Set<String> owned,Map<String,JsonObject> active){for(var v:rows){var r=v.getAsJsonObject();String id=r.get("id").getAsString();if(!owned.contains(id)||!r.has("lifecycle")||!"active".equals(r.get("lifecycle").getAsString())||r.has("hidden")&&r.get("hidden").getAsBoolean()||r.has("homeProjection")&&"shared-political".equals(r.get("homeProjection").getAsString()))continue;if(home(r)!=null)active.put(key(kind,id),r);}}
 boolean absent(String kind,String id){return !ledger.contains(path(key(kind,id)));}
 boolean reconcile(JsonArray clans,JsonArray companies,Set<String> owned,Set<String> towns,JsonArray review)throws Exception{
  if(!Bukkit.isPrimaryThread())throw new IllegalStateException("Home NPC mutation must run on the game thread");Map<String,JsonObject> active=new TreeMap<>();desired(clans,"clan",owned,active);desired(companies,"company",towns,active);Set<String> retained=new HashSet<>();if(review!=null)for(var v:review){var r=v.getAsJsonObject();if(Set.of("clan","company").contains(r.get("kind").getAsString()))retained.add(key(r.get("kind").getAsString(),r.get("id").getAsString()));}
  boolean complete=true;for(var entry:active.entrySet())if(!retained.contains(entry.getKey()))try{project(entry.getKey(),entry.getValue(),home(entry.getValue()));}catch(Exception pending){complete=false;plugin.getLogger().warning("Home NPC pending: "+entry.getKey()+" ("+pending.getMessage()+")");}
  for(String kind:List.of("clan","company")){var section=ledger.getConfigurationSection(kind);if(section==null)continue;for(String id:new HashSet<>(section.getKeys(false))){String k=key(kind,id);if(active.containsKey(k)||retained.contains(k))continue;Location old=saved(k);if(old==null){complete=false;continue;}LivingEntity e=find(k,old);
   if(!com.dunerealms.npc.CitizensBridge.removeRegistered(old.getWorld(),KEY,k)){complete=false;continue;}
   if(e!=null&&e.isValid())e.remove();ledger.set(path(k),null);}}
  var target=file.toPath();java.nio.file.Files.createDirectories(target.getParent());String content=ledger.saveToString();if(!java.nio.file.Files.exists(target)||!java.nio.file.Files.readString(target).equals(content)){var staging=target.resolveSibling("home-npc-projection.yml.tmp");java.nio.file.Files.writeString(staging,content);try{java.nio.file.Files.move(staging,target,java.nio.file.StandardCopyOption.REPLACE_EXISTING,java.nio.file.StandardCopyOption.ATOMIC_MOVE);}catch(java.nio.file.AtomicMoveNotSupportedException unsupported){java.nio.file.Files.move(staging,target,java.nio.file.StandardCopyOption.REPLACE_EXISTING);}}
  return complete;
 }
}
