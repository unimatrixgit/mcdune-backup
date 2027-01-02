package com.dunerealms.jarvis;

import com.google.gson.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.bukkit.plugin.Plugin;
import static com.dunerealms.jarvis.NativeReflection.*;

/** Native towns for companies, nations for holdings/offices. JARVIS keeps the full deed hierarchy. */
final class TownyAdapter {
 boolean absent(String id)throws ReflectiveOperationException{return town(id)==null;}
 private final Object universe,data;private final Set<String> towns,nations;
 TownyAdapter(Plugin plugin,Set<String> towns,Set<String> nations)throws ReflectiveOperationException {
  this.towns=towns;this.nations=nations;
  if(!plugin.getDescription().getVersion().equals("0.103.2.0"))throw new IllegalStateException("Review the adapter before upgrading Towny");
  universe=callStatic(plugin.getClass().getClassLoader().loadClass("com.palmergames.bukkit.towny.TownyUniverse"),"getInstance");data=call(universe,"getDataSource");
 }
 private static String nativeName(String name,String id){String clean=name.replaceAll("[^A-Za-z0-9_-]","_").replaceAll("_+","_");if(clean.isBlank())clean="Organisation";return clean.substring(0,Math.min(clean.length(),13))+"_"+id.substring(0,6);}
 private Object town(String id)throws ReflectiveOperationException{return call(universe,"getTown",UUID.fromString(id));}
 private Object nation(String id)throws ReflectiveOperationException{return call(universe,"getNation",UUID.fromString(id));}
 private Object resident(String uuid,String name)throws ReflectiveOperationException {
  UUID id=UUID.fromString(uuid);Object r=call(universe,"getResident",id);if(r!=null)return r;
  String safe=name.matches("[A-Za-z0-9_]{1,16}")?name:"key_"+uuid.replace("-","").substring(0,12);
  Object collision=call(universe,"getResident",safe);if(collision!=null)throw new IllegalStateException("Native resident name collision");
  return call(data,"newResident",safe,id);
 }
 private Object npc(String id)throws ReflectiveOperationException {
  String uuid=UUID.nameUUIDFromBytes(("jarvis:towny-custodian:"+id).getBytes(StandardCharsets.UTF_8)).toString();
  Object r=resident(uuid,"jv_"+id.replace("-","").substring(0,12));call(r,"setNPC",true);return r;
 }
 private Object ensureTown(String id,String name)throws ReflectiveOperationException {
  Object t=town(id);if(t!=null&&!towns.contains(id))throw new IllegalStateException("Town identity is not managed by JARVIS");
  String desired=nativeName(name,id);
  if(t==null){call(universe,"newTownInternal",desired,UUID.fromString(id));t=town(id);towns.add(id);
   Object caretaker=npc(id);call(caretaker,"setTown",t);call(t,"setMayor",caretaker);call(data,"saveResident",caretaker);call(data,"saveTown",t);
  }else if(!desired.equals(call(t,"getName")))call(data,"renameTown",t,desired);
  return t;
 }
 private Object ensureNation(String id,String name,Object capital)throws ReflectiveOperationException {
  Object n=nation(id);if(n!=null&&!nations.contains(id))throw new IllegalStateException("Nation identity is not managed by JARVIS");
  String desired=nativeName(name,id);
  if(n==null){call(data,"newNation",desired,UUID.fromString(id));n=nation(id);nations.add(id);assignNation(capital,n);call(n,"setCapital",capital);call(data,"saveTown",capital);call(data,"saveNation",n);
  }else if(!desired.equals(call(n,"getName")))call(data,"renameNation",n,desired);
  return n;
 }
 private void assignNation(Object t,Object n)throws ReflectiveOperationException {
  Object old=(boolean)call(t,"hasNation")?call(t,"getNation"):null;
  if(old==n)return;if(old!=null&&!nations.contains(call(old,"getUUID").toString()))throw new IllegalStateException("Town belongs to an unmanaged nation");
  if(old!=null)call(t,"removeNation");call(t,"setNation",n);call(data,"saveTown",t);call(data,"saveNation",n);if(old!=null)call(data,"saveNation",old);
 }
 int reconcile(JsonArray companyRows,JsonArray officeRows)throws ReflectiveOperationException {
  Map<String,JsonObject> companies=new TreeMap<>(),offices=new TreeMap<>();
  for(var v:companyRows){var r=v.getAsJsonObject();if("active".equals(r.get("lifecycle").getAsString())&&!r.get("hidden").getAsBoolean())companies.put(r.get("id").getAsString(),r);}
  for(var v:officeRows){var r=v.getAsJsonObject();offices.put(r.get("id").getAsString(),r);}
  int before=towns.size()+nations.size();
  for(var r:companies.values())ensureTown(r.get("id").getAsString(),r.get("name").getAsString());
  Map<String,Object> officeNations=new HashMap<>();
  for(var r:offices.values()){String id=r.get("id").getAsString();Object cap=ensureTown(id,r.get("name").getAsString());Object n=ensureNation(id,r.get("name").getAsString(),cap);officeNations.put(r.get("officeKey").getAsString(),n);}
  for(var r:companies.values()){
   String id=r.get("id").getAsString(),root=id;JsonObject node=r;var seen=new HashSet<String>();Object office=null;
   while(node.has("parent")&&!node.get("parent").isJsonNull()){
    if(!seen.add(root))throw new IllegalStateException("Company parent cycle");var p=node.getAsJsonObject("parent");String kind=p.get("kind").getAsString(),parent=p.get("id").getAsString();
    if(kind.equals("politics")){office=officeNations.get(parent);if(office==null)throw new IllegalStateException("Political nation not available");break;}
    if(!kind.equals("company")||!companies.containsKey(parent))break;
    root=parent;node=companies.get(root);
   }
   Object n=office!=null?office:ensureNation(root,companies.get(root).get("name").getAsString(),town(root));assignNation(town(id),n);
  }
  // One resident town is a Towny rule. Other company affiliations use native trust;
  // they never evict a player's existing company just to grant another membership.
  for(var r:companies.values()){
   String id=r.get("id").getAsString();Object t=town(id);Set<String> desired=new HashSet<>();Object caretaker=npc(id);
   String owner=null;for(var v:r.getAsJsonArray("members")){var m=v.getAsJsonObject();if("owner".equals(m.get("role").getAsString()))owner=m.get("uuid").getAsString();}
   if(!Objects.equals(owner,call(call(t,"getMayor"),"getUUID").toString())&&call(t,"getMayor")!=caretaker){call(t,"setMayor",caretaker);call(data,"saveTown",t);}
   for(var v:r.getAsJsonArray("members")){var m=v.getAsJsonObject();String uuid=m.get("uuid").getAsString();desired.add(uuid);Object person=resident(uuid,m.get("name").getAsString());
    if(!(boolean)call(t,"hasTrustedResident",person)){call(t,"addTrustedResident",person);call(data,"saveTown",t);}
    if(!(boolean)call(person,"hasTown")){call(person,"setTown",t);call(data,"saveResident",person);call(data,"saveTown",t);}
    if(call(person,"getTown")==t){String role=m.get("role").getAsString();
     if(role.equals("owner")&&call(t,"getMayor")!=person){call(t,"setMayor",person);call(data,"saveTown",t);}
     boolean assistant=role.equals("officer");if(assistant!=(boolean)call(person,"hasTownRank","assistant")){call(person,assistant?"addTownRank":"removeTownRank","assistant");call(data,"saveResident",person);}
    }
   }
   for(var p:new ArrayList<>((Collection<?>)call(t,"getResidents"))){if(p==caretaker||desired.contains(call(p,"getUUID").toString()))continue;if(call(t,"getMayor")==p)call(t,"setMayor",caretaker);call(p,"removeTown");call(data,"saveResident",p);call(data,"saveTown",t);}
   if(r.has("managers"))for(var v:r.getAsJsonArray("managers")){var m=v.getAsJsonObject();desired.add(m.get("uuid").getAsString());Object p=resident(m.get("uuid").getAsString(),m.get("name").getAsString());if(!(boolean)call(t,"hasTrustedResident",p)){call(t,"addTrustedResident",p);call(data,"saveTown",t);}}
   for(var p:new ArrayList<>((Collection<?>)call(t,"getTrustedResidents")))if(!desired.contains(call(p,"getUUID").toString())){call(t,"removeTrustedResident",p);call(data,"saveTown",t);}
  }
  for(var r:offices.values()){
   String id=r.get("id").getAsString();Object cap=town(id),caretaker=npc(id);JsonObject leader=r.get("leader").isJsonNull()?null:r.getAsJsonObject("leader");String owner=leader==null?null:leader.get("uuid").getAsString();
   if(!Objects.equals(owner,call(call(cap,"getMayor"),"getUUID").toString())&&call(cap,"getMayor")!=caretaker)call(cap,"setMayor",caretaker);
   for(var p:new ArrayList<>((Collection<?>)call(cap,"getResidents")))if(p!=caretaker&&!Objects.equals(owner,call(p,"getUUID").toString())){call(p,"removeTown");call(data,"saveResident",p);}
   for(var p:new ArrayList<>((Collection<?>)call(cap,"getTrustedResidents")))if(!Objects.equals(owner,call(p,"getUUID").toString()))call(cap,"removeTrustedResident",p);
   if(leader!=null){Object p=resident(owner,leader.get("name").getAsString());call(cap,"addTrustedResident",p);if(!(boolean)call(p,"hasTown")){call(p,"setTown",cap);call(data,"saveResident",p);}if(call(p,"getTown")==cap)call(cap,"setMayor",p);}
   call(data,"saveTown",cap);call(data,"saveNation",nation(id));
  }
  for(var v:companyRows){var r=v.getAsJsonObject();String id=r.get("id").getAsString();if("archived".equals(r.get("lifecycle").getAsString())&&towns.contains(id)&&town(id)!=null){call(data,"removeTown",town(id),false);towns.remove(id);}}
  return towns.size()+nations.size()-before;
 }
}
