package com.dunerealms.jarvis;

import static com.dunerealms.jarvis.NativeReflection.call;

import java.util.*;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.plugin.Plugin;

/** Legacy ClanDirectory over MedievalFactions. Used only while native.backend is legacy. */
final class FactionClanDirectory implements ClanDirectory {
 private final Object factions;
 FactionClanDirectory(Plugin mf)throws ReflectiveOperationException{
  if(mf==null||!mf.isEnabled())throw new IllegalStateException("MedievalFactions unavailable");
  factions=call(call(mf,"getServices"),"getFactionService");
 }
 private String id(Object faction)throws ReflectiveOperationException{return String.valueOf(call(faction,"getId"));}
 private String nm(Object faction)throws ReflectiveOperationException{return String.valueOf(call(faction,"getName"));}
 @Override public String clanOf(UUID player){try{Object f=call(factions,"getFactionByPlayerId",player.toString());return f==null?null:id(f);}catch(ReflectiveOperationException|RuntimeException unknown){return null;}}
 @Override public String name(String id){try{Object f=call(factions,"getFactionByFactionId",id);return f==null?null:nm(f);}catch(ReflectiveOperationException|RuntimeException unknown){return null;}}
 @Override public String idByName(String name){try{for(Object f:(List<?>)call(factions,"getFactions"))if(nm(f).equalsIgnoreCase(name))return id(f);}catch(ReflectiveOperationException|RuntimeException unknown){}return null;}
 @Override public List<String> names(){try{var out=new ArrayList<String>();for(Object f:(List<?>)call(factions,"getFactions"))out.add(nm(f));return out;}catch(ReflectiveOperationException|RuntimeException unavailable){return List.of();}}
 @Override public Location home(String clanId){
  try{Object f=call(factions,"getFactionByFactionId",clanId);if(f==null)return null;Object position=call(f,"getHome");if(position==null)return null;
   Object world=position.getClass().getMethod("getWorldId").invoke(position);World w=Bukkit.getWorld(UUID.fromString(String.valueOf(world)));if(w==null)return null;
   double x=((Number)position.getClass().getMethod("getX").invoke(position)).doubleValue(),y=((Number)position.getClass().getMethod("getY").invoke(position)).doubleValue(),z=((Number)position.getClass().getMethod("getZ").invoke(position)).doubleValue();
   return new Location(w,x,y,z);
  }catch(ReflectiveOperationException|RuntimeException unavailable){return null;}
 }
 @Override public long homeRevision(String clanId){return -1;}
}
