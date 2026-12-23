package com.dunerealms.jarvis;
import com.google.gson.*;
import org.bukkit.*;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.configuration.file.YamlConfiguration;
import java.nio.file.*;
import java.util.*;
import static com.dunerealms.jarvis.NativeReflection.*;

/** Only the Home Block is native. Unrelated native and WorldEdit claims remain untouched. */
final class NativeHomes {
 private final Path receipts;private final YamlConfiguration ledger;
 NativeHomes(JavaPlugin plugin){receipts=plugin.getDataFolder().toPath().resolve("home-projection.yml");ledger=YamlConfiguration.loadConfiguration(receipts.toFile());}
 private JsonObject home(JsonObject row){return row.has("homeBlock")&&!row.get("homeBlock").isJsonNull()?row.getAsJsonObject("homeBlock"):null;}
 private Location location(JsonObject home){if(home==null||!"minecraft".equals(home.get("source").getAsString()))return null;World world=Bukkit.getWorld(UUID.fromString(home.get("worldUuid").getAsString()));if(world==null)return null;var p=home.getAsJsonObject("position");return new Location(world,p.get("x").getAsDouble()+.5,p.get("y").getAsDouble(),p.get("z").getAsDouble()+.5);}
 private String receipt(String kind,String id){return ledger.getString(kind+"."+id,"");}
 private String marker(Location at){return at.getWorld().getUID()+":"+Math.floorDiv(at.getBlockX(),16)+":"+Math.floorDiv(at.getBlockZ(),16);}
 private void remember(String kind,String id,Location at){ledger.set(kind+"."+id,marker(at));}
 private List<int[]> chunks(JsonObject row,Location at){
  var result=new ArrayList<int[]>();var seen=new HashSet<String>();
  if(row.has("claimedChunks"))for(var value:row.getAsJsonArray("claimedChunks")){var c=value.getAsJsonObject();int x=c.get("x").getAsInt(),z=c.get("z").getAsInt();if(seen.add(x+":"+z))result.add(new int[]{x,z});if(result.size()>10000)throw new IllegalStateException("Estate exceeds the native projection bound");}
  int x=Math.floorDiv(at.getBlockX(),16),z=Math.floorDiv(at.getBlockZ(),16);if(seen.add(x+":"+z))result.add(new int[]{x,z});return result;
 }
 void factions(JsonArray rows,Set<String> owned)throws Exception{
  var plugin=Bukkit.getPluginManager().getPlugin("MedievalFactions");var loader=plugin.getClass().getClassLoader();var services=call(plugin,"getServices");var factions=call(services,"getFactionService");var claims=call(services,"getClaimService");
  for(var v:rows){var row=v.getAsJsonObject();String id=row.get("id").getAsString();if(!owned.contains(id)||!"active".equals(row.get("lifecycle").getAsString())||row.get("hidden").getAsBoolean())continue;var h=home(row);Location at=location(h);Object faction=call(factions,"getFactionByFactionId",id);if(faction==null)continue;
   if(h==null){if(!receipt("clan",id).isEmpty()&&call(faction,"getHome")!=null)saveFactionHome(factions,faction,plugin,null);continue;}
   if(at==null)continue;
   // A political military counterpart shares the existing office vault. Its
   // native home points there without claiming the same estate a second time.
   if(row.has("homeProjection")&&"shared-political".equals(row.get("homeProjection").getAsString())){Object position=construct(loader.loadClass("com.dansplugins.factionsystem.area.MfPosition"),at.getWorld().getUID(),at.getX(),at.getY(),at.getZ(),0f,0f);if(!position.equals(call(faction,"getHome")))saveFactionHome(factions,faction,plugin,position);continue;}
   int x=Math.floorDiv(at.getBlockX(),16),z=Math.floorDiv(at.getBlockZ(),16);UUID world=at.getWorld().getUID();Object claim=call(claims,"getClaim",world,x,z);
   var estate=chunks(row,at);
   // Check the whole expansion before writing its first chunk. Never take a
   // foreign native claim merely because a central projection names it.
   for(var c:estate){var existing=call(claims,"getClaim",world,c[0],c[1]);if(existing!=null&&!id.equals(call(existing,"getFactionId")))throw new IllegalStateException("Estate overlaps another native faction");}
   for(var c:estate)if(call(claims,"getClaim",world,c[0],c[1])==null)result(call(claims,"save",construct(loader.loadClass("com.dansplugins.factionsystem.claim.MfClaimedChunk"),world,c[0],c[1],id,null)));
   Object position=construct(loader.loadClass("com.dansplugins.factionsystem.area.MfPosition"),world,at.getX(),at.getY(),at.getZ(),0f,0f);
   if(!position.equals(call(faction,"getHome")))saveFactionHome(factions,faction,plugin,position);
   String old=receipt("clan",id);if(!old.isEmpty()&&!old.equals(marker(at))){String[] parts=old.split(":");Object previous=call(claims,"getClaim",UUID.fromString(parts[0]),Integer.parseInt(parts[1]),Integer.parseInt(parts[2]));if(previous!=null&&id.equals(call(previous,"getFactionId")))result(call(claims,"delete",previous));}remember("clan",id,at);
  }
 }
 private void saveFactionHome(Object service,Object faction,Object plugin,Object position)throws Exception{result(call(service,"save",copyFaction(faction,plugin,(String)call(faction,"getName"),(String)call(faction,"getDescription"),(List<?>)call(faction,"getMembers"),call(faction,"getFlags"),position)));}
 void towns(JsonArray rows,String kind,Set<String> owned)throws Exception{
  var plugin=Bukkit.getPluginManager().getPlugin("Towny");var loader=plugin.getClass().getClassLoader();var universe=callStatic(loader.loadClass("com.palmergames.bukkit.towny.TownyUniverse"),"getInstance");var data=call(universe,"getDataSource");
  for(var v:rows){var row=v.getAsJsonObject();String id=row.get("id").getAsString();if(!owned.contains(id)||!"active".equals(row.get("lifecycle").getAsString())||row.has("hidden")&&row.get("hidden").getAsBoolean())continue;Location at=location(home(row));if(at==null)continue;Object town=call(universe,"getTown",UUID.fromString(id));if(town==null)continue;
   Object coord=callStatic(loader.loadClass("com.palmergames.bukkit.towny.object.WorldCoord"),"parseWorldCoord",at);Object block=call(universe,"getTownBlockOrNull",coord);
   var estate=chunks(row,at);
   for(var c:estate){Object chunkCoord=construct(loader.loadClass("com.palmergames.bukkit.towny.object.WorldCoord"),at.getWorld().getName(),c[0],c[1]);Object existing=call(universe,"getTownBlockOrNull",chunkCoord);if(existing!=null&&call(existing,"getTownOrNull")!=town)throw new IllegalStateException("Estate overlaps another native town");}
   for(var c:estate){Object chunkCoord=construct(loader.loadClass("com.palmergames.bukkit.towny.object.WorldCoord"),at.getWorld().getName(),c[0],c[1]);if(call(universe,"getTownBlockOrNull",chunkCoord)==null){Object added=construct(loader.loadClass("com.palmergames.bukkit.towny.object.TownBlock"),chunkCoord);call(added,"setTown",town);call(universe,"addTownBlock",added);call(data,"saveTownBlock",added);}}
   block=call(universe,"getTownBlockOrNull",coord);
   call(town,"forceSetHomeBlock",block);call(town,"setSpawn",at);call(town,"setPVP",false);call(data,"saveTown",town);
   if(kind.equals("protected")){Object nation=call(universe,"getNation",UUID.fromString(id));if(nation!=null){call(nation,"setSpawn",at);call(data,"saveNation",nation);}}
   String old=receipt(kind,id);if(!old.isEmpty()&&!old.equals(marker(at))){String[] parts=old.split(":");World world=Bukkit.getWorld(UUID.fromString(parts[0]));if(world!=null){Object oldCoord=construct(loader.loadClass("com.palmergames.bukkit.towny.object.WorldCoord"),world.getName(),Integer.parseInt(parts[1]),Integer.parseInt(parts[2]));Object previous=call(universe,"getTownBlockOrNull",oldCoord);if(previous!=null&&call(previous,"getTownOrNull")==town)call(data,"removeTownBlock",previous);}}remember(kind,id,at);
  }
 }
 void save()throws Exception{Files.createDirectories(receipts.getParent());String text=ledger.saveToString();if(Files.exists(receipts)&&Files.readString(receipts).equals(text))return;Path temp=receipts.resolveSibling("home-projection.yml.tmp");Files.writeString(temp,text);try{Files.move(temp,receipts,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);}catch(AtomicMoveNotSupportedException unsupported){Files.move(temp,receipts,StandardCopyOption.REPLACE_EXISTING);}}
}
