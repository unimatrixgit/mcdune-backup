package com.dunerealms.jarvis;
import com.google.gson.*;
import java.nio.file.*;
import java.util.*;
import org.bukkit.*;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.Plugin;
import static com.dunerealms.jarvis.NativeReflection.*;
/** Only centrally approved estate chunks; never edits an unmanaged region. */
final class NativeWorldGuard {
 private final Path path;private final YamlConfiguration ledger;private final ClassLoader loader;private final Object container,removeStrategy;
 private final boolean openContainers;
 NativeWorldGuard(Plugin plugin)throws ReflectiveOperationException{
  openContainers=plugin.getConfig().getBoolean("worldguard.open-containers",true);
  var wg=Bukkit.getPluginManager().getPlugin("WorldGuard");if(wg==null||!wg.isEnabled())throw new IllegalStateException("WorldGuard unavailable");loader=wg.getClass().getClassLoader();
  container=call(call(callStatic(loader.loadClass("com.sk89q.worldguard.WorldGuard"),"getInstance"),"getPlatform"),"getRegionContainer");
  removeStrategy=loader.loadClass("com.sk89q.worldguard.protection.managers.RemovalStrategy").getField("UNSET_PARENT_IN_CHILDREN").get(null);
  path=plugin.getDataFolder().toPath().resolve("worldguard-projection.yml");ledger=YamlConfiguration.loadConfiguration(path.toFile());
 }
 /** Containers in estates are deliberately unprotected (raids, theft); building stays member-only. */
 private void openContainers(Object region)throws Exception{
  if(!openContainers)return;
  Object flag=loader.loadClass("com.sk89q.worldguard.protection.flags.Flags").getField("CHEST_ACCESS").get(null);
  @SuppressWarnings({"unchecked","rawtypes"}) Object allow=Enum.valueOf((Class)loader.loadClass("com.sk89q.worldguard.protection.flags.StateFlag$State"),"ALLOW");
  call(region,"setFlag",flag,allow);
 }
 static String prefix(String kind,String id){if(!Set.of("clan","company","protected").contains(kind))throw new IllegalArgumentException("Invalid estate kind");return "dr_"+kind+"_"+UUID.fromString(id).toString().replace("-","");}
 private Object manager(World world)throws Exception{Object m=call(container,"get",callStatic(loader.loadClass("com.sk89q.worldedit.bukkit.BukkitAdapter"),"adapt",world));if(m==null)throw new IllegalStateException("WorldGuard region storage unavailable");return m;}
 private Object vector(int x,int y,int z)throws Exception{return callStatic(loader.loadClass("com.sk89q.worldedit.math.BlockVector3"),"at",x,y,z);}
 private Object domain(Set<UUID> people)throws Exception{Object d=construct(loader.loadClass("com.sk89q.worldguard.domains.DefaultDomain"));for(UUID id:people)call(d,"addPlayer",id);return d;}
 private void remove(String key)throws Exception{
  String value=ledger.getString(key+".world","");if(value.isBlank())return;World world=Bukkit.getWorld(UUID.fromString(value));if(world==null)throw new IllegalStateException("Previous estate world is not loaded");Object m=manager(world);
  for(String region:ledger.getStringList(key+".regions")){if(!region.startsWith(prefix(key.substring(0,key.indexOf('.')),key.substring(key.indexOf('.')+1))+"_c_"))throw new IllegalStateException("Invalid WorldGuard ownership receipt");call(m,"removeRegion",region,removeStrategy);}call(m,"saveChanges");ledger.set(key,null);
 }
 void reconcile(JsonArray rows,String kind,JsonArray wars)throws Exception{
  if(!Bukkit.isPrimaryThread())throw new IllegalStateException("Project WorldGuard on the server thread");
  for(var entry:rows){var row=entry.getAsJsonObject();String id=row.get("id").getAsString(),key=kind+"."+id;
   if(!"active".equals(row.get("lifecycle").getAsString())||row.has("hidden")&&row.get("hidden").getAsBoolean()){remove(key);continue;}
   if(!row.has("homeBlock")||row.get("homeBlock").isJsonNull()){remove(key);continue;}
   var home=row.getAsJsonObject("homeBlock");World world=Bukkit.getWorld(UUID.fromString(home.get("worldUuid").getAsString()));if(world==null)continue;
   String oldWorld=ledger.getString(key+".world","");if(!oldWorld.isBlank()&&!world.getUID().toString().equals(oldWorld))remove(key);
   var members=new TreeSet<UUID>();if(row.has("members")&&!row.get("members").isJsonNull())for(var m:row.getAsJsonArray("members"))members.add(UUID.fromString(m.getAsJsonObject().get("uuid").getAsString()));
   if(row.has("managers")&&!row.get("managers").isJsonNull())for(var m:row.getAsJsonArray("managers"))members.add(UUID.fromString(m.getAsJsonObject().get("uuid").getAsString()));
   if(row.has("leader")&&!row.get("leader").isJsonNull())members.add(UUID.fromString(row.getAsJsonObject("leader").get("uuid").getAsString()));
   var chunks=row.getAsJsonArray("claimedChunks");if(chunks==null||chunks.size()>10000)throw new IllegalStateException("Invalid WorldGuard estate bound");
   Object m=manager(world);var previous=new HashSet<>(ledger.getStringList(key+".regions"));var desired=new TreeSet<String>();var objects=new ArrayList<Object>();
   for(var v:chunks){var c=v.getAsJsonObject();int x=c.get("x").getAsInt(),z=c.get("z").getAsInt();int bx=Math.multiplyExact(x,16),bz=Math.multiplyExact(z,16);String regionId=prefix(kind,id)+"_c_"+x+"_"+z;
    if(call(m,"getRegion",regionId)!=null&&!previous.contains(regionId))throw new IllegalStateException("WorldGuard region is not managed by JARVIS");
    Object region=construct(loader.loadClass("com.sk89q.worldguard.protection.regions.ProtectedCuboidRegion"),regionId,vector(bx,world.getMinHeight(),bz),vector(Math.addExact(bx,15),world.getMaxHeight()-1,Math.addExact(bz,15)));
    call(region,"setMembers",domain(members));call(region,"setOwners",domain(Set.of()));call(region,"setPriority",0);openContainers(region);objects.add(region);desired.add(regionId);
   }
   // Validate the full batch before mutating its first region. WG's default
   // membership build rules apply; no global allow flag or permission bypass.
   for(Object region:objects)call(m,"addRegion",region);
   for(String region:previous)if(!desired.contains(region))call(m,"removeRegion",region,removeStrategy);
   call(m,"saveChanges");ledger.set(key+".world",world.getUID().toString());ledger.set(key+".regions",new ArrayList<>(desired));save();
  }
  save();
 }
 boolean absent(String kind,String id)throws Exception{if(ledger.contains(kind+"."+id))return false;String prefix=prefix(kind,id);for(World world:Bukkit.getWorlds()){var regions=(Map<?,?>)call(manager(world),"getRegions");if(regions.keySet().stream().anyMatch(k->k.toString().equals(prefix)||k.toString().startsWith(prefix+"_")))return false;}return true;}
 private void save()throws Exception{String text=ledger.saveToString();if(Files.exists(path)&&Files.readString(path).equals(text))return;Files.createDirectories(path.getParent());Path temp=path.resolveSibling(path.getFileName()+".tmp");Files.writeString(temp,text);Files.move(temp,path,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);}
}
