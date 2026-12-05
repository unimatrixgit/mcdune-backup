package com.dunerealms.jarvis;

import java.util.*;
import java.util.function.Supplier;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;

/** ClanDirectory over the current central projection. */
final class CentralClanDirectory implements ClanDirectory {
 private final Supplier<OrganisationDirectory> source;
 CentralClanDirectory(Supplier<OrganisationDirectory> source){this.source=source;}
 @Override public String clanOf(UUID player){return source.get().clanOfPlayer(player);}
 @Override public String name(String id){var g=source.get().clan(id);return g==null?null:g.name();}
 @Override public String idByName(String name){for(var g:source.get().clans())if(g.name().equalsIgnoreCase(name))return g.id();return null;}
 @Override public List<String> names(){var out=new ArrayList<String>();for(var g:source.get().clans())out.add(g.name());return out;}
 @Override public Location home(String id){var g=source.get().clan(id);if(g==null||g.home()==null)return null;World w=Bukkit.getWorld(g.home().world());return w==null?null:new Location(w,g.home().x(),g.home().y(),g.home().z());}
 @Override public long homeRevision(String id){var g=source.get().clan(id);return g==null||g.home()==null?-1:g.home().revision();}
}
