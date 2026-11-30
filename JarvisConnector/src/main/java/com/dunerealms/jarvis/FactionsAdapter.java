package com.dunerealms.jarvis;

import com.google.gson.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.bukkit.plugin.Plugin;
import static com.dunerealms.jarvis.NativeReflection.*;

/** Current clan deeds project into the native plugin; claims, power and combat remain native. */
final class FactionsAdapter {
 boolean absent(String id)throws ReflectiveOperationException{return faction(id)==null;}
 private final Plugin plugin;
 private final Object factions,players,relationships;
 private final ClassLoader loader;
 private final Set<String> owned;
 FactionsAdapter(Plugin plugin,Set<String> owned)throws ReflectiveOperationException {
  this.plugin=plugin;this.owned=owned;loader=plugin.getClass().getClassLoader();
  if(!plugin.getDescription().getVersion().equals("11.1.0"))throw new IllegalStateException("Review the native adapter before upgrading MedievalFactions");
  var services=call(plugin,"getServices");factions=call(services,"getFactionService");players=call(services,"getPlayerService");relationships=call(services,"getFactionRelationshipService");
 }
 private Class<?> type(String name)throws ClassNotFoundException{return loader.loadClass("com.dansplugins.factionsystem."+name);}
 Object faction(String id)throws ReflectiveOperationException{return call(factions,"getFactionByFactionId",id);}
 int reconcile(JsonArray records)throws ReflectiveOperationException {
  int changed=0;
  // First remove obsolete memberships from managed factions, so a transfer can move safely.
  Map<String,String> desiredOwner=new HashMap<>();
  for(var value:records){var r=value.getAsJsonObject();if(!"active".equals(r.get("lifecycle").getAsString())||r.get("hidden").getAsBoolean())continue;
   for(var member:r.getAsJsonArray("members")){String uuid=member.getAsJsonObject().get("uuid").getAsString();UUID.fromString(uuid);if(desiredOwner.put(uuid,r.get("id").getAsString())!=null)throw new IllegalStateException("Ambiguous clan membership");}
  }
  for(var value:records){var r=value.getAsJsonObject();String id=r.get("id").getAsString();UUID.fromString(id);
   if("archived".equals(r.get("lifecycle").getAsString())&&owned.contains(id)&&faction(id)!=null){result(call(factions,"deleteFactionByFactionId",id));owned.remove(id);changed++;}
  }
  for(var value:records){var r=value.getAsJsonObject();String id=r.get("id").getAsString();UUID.fromString(id);Object old=faction(id);
   if(old!=null&&!owned.contains(id))throw new IllegalStateException("Native faction identity is not managed by JARVIS");
   if(old==null||!"active".equals(r.get("lifecycle").getAsString()))continue;
   var kept=new ArrayList<Object>();for(var m:(List<?>)call(old,"getMembers")){String uuid=(String)call(m,"getPlayerId");if(id.equals(desiredOwner.get(uuid)))kept.add(m);}
   if(kept.size()!=((List<?>)call(old,"getMembers")).size())result(call(factions,"save",copyFaction(old,plugin,(String)call(old,"getName"),(String)call(old,"getDescription"),kept,call(old,"getFlags"))));
  }
  for(var value:records){var r=value.getAsJsonObject();String id=r.get("id").getAsString();Object old=faction(id);
   if(!"active".equals(r.get("lifecycle").getAsString())){if(old!=null&&owned.contains(id)){result(call(factions,"deleteFactionByFactionId",id));owned.remove(id);changed++;}continue;}
   // A hidden smuggler organisation must not leak into the native public list.
   if(r.get("hidden").getAsBoolean())continue;
   String name=r.get("tag").getAsString(),description=r.get("name").getAsString()+" · "+r.get("description").getAsString();
   if(name.isBlank())throw new IllegalStateException("Current clan tag required");
   if(old==null){old=result(call(factions,"createFaction",name,id));owned.add(id);changed++;}
   var roles=call(old,"getRoles");var members=new ArrayList<Object>();
   for(var entry:r.getAsJsonArray("members")){var m=entry.getAsJsonObject();String uuid=m.get("uuid").getAsString(),role=switch(m.get("role").getAsString()){case "owner"->"Owner";case "officer"->"Officer";default->"Member";};
    Object existing=call(factions,"getFactionByPlayerId",uuid);if(existing!=null&&!id.equals(call(existing,"getId")))throw new IllegalStateException("Player belongs to an unmanaged native faction");
    Object person=call(players,"getPlayerByPlayerId",uuid);
    if(person==null)person=result(call(players,"save",construct(type("player.MfPlayer"),plugin,uuid,m.get("name").getAsString(),null)));
    if(m.has("reputation")){
     var rep=m.get("reputation");double power=ReputationPower.fromLevel(rep.isJsonNull()?null:rep.getAsJsonObject().get("level").getAsInt());
     Object fixed=call(person,"getFixedPower");
     if(fixed==null||Double.compare(((Number)fixed).doubleValue(),power)!=0||Double.compare(((Number)call(person,"getPower")).doubleValue(),power)!=0)result(call(players,"save",copyPlayerPower(person,power)));
    }
    Object nativeRole=null;for(var candidate:(Iterable<?>)roles)if(role.equals(call(candidate,"getName"))){nativeRole=candidate;break;}
    if(nativeRole==null)throw new IllegalStateException("Native default role unavailable");
    members.add(construct(type("faction.MfFactionMember"),uuid,nativeRole,null));
   }
   var flags=call(old,"getFlags");
   if(r.get("protected").getAsBoolean())flags=call(flags,"plus",Map.of(call(call(plugin,"getFlags"),"isNeutral"),true));
   if(!name.equals(call(old,"getName"))||!description.equals(call(old,"getDescription"))||!members.equals(call(old,"getMembers"))||!call(flags,"getValuesByName").equals(call(call(old,"getFlags"),"getValuesByName"))){result(call(factions,"save",copyFaction(old,plugin,name,description,members,flags)));changed++;}
  }
  for(var value:records){var r=value.getAsJsonObject();if(!"active".equals(r.get("lifecycle").getAsString())||r.get("hidden").getAsBoolean())continue;
   String childId=r.get("id").getAsString();
   if(!r.has("parent")||r.get("parent").isJsonNull()||!"clan".equals(r.getAsJsonObject("parent").get("kind").getAsString())){relation("parent:"+childId,"","","LIEGE",false);relation("parent:"+childId+":reverse","","","VASSAL",false);continue;}
   var p=r.getAsJsonObject("parent");if(!"clan".equals(p.get("kind").getAsString()))continue;String child=r.get("id").getAsString(),parent=p.get("id").getAsString();
   if(faction(child)!=null&&faction(parent)!=null){relation("parent:"+child,child,parent,"LIEGE",true);relation("parent:"+child+":reverse",parent,child,"VASSAL",true);}
  }return changed;
 }
 boolean war(JsonObject war)throws ReflectiveOperationException {
  String key=war.get("keyId").getAsString();boolean active=war.get("active").getAsBoolean();
  if(!active){relation("war:"+key,"","","AT_WAR",false);relation("war:"+key+":reverse","","","AT_WAR",false);return true;}
  String a=war.get("attackerId").getAsString(),b=war.get("defenderId").getAsString();if(!owned.contains(a)||!owned.contains(b)||faction(a)==null||faction(b)==null)return false;
  relation("war:"+key,a,b,"AT_WAR",active);relation("war:"+key+":reverse",b,a,"AT_WAR",active);return true;
 }
 private void relation(String source,String a,String b,String kind,boolean active)throws ReflectiveOperationException {
  String id=UUID.nameUUIDFromBytes(("jarvis:"+source).getBytes(StandardCharsets.UTF_8)).toString();var existing=call(relationships,"getRelationshipByRelationshipId",id);
  if(!active){if(existing!=null)result(call(relationships,"deleteRelationshipByRelationshipId",id));return;}
  if(existing!=null&&a.equals(call(existing,"getFactionId"))&&b.equals(call(existing,"getTargetId"))&&kind.equals(call(existing,"getType").toString()))return;
  @SuppressWarnings({"unchecked","rawtypes"}) Object nativeType=Enum.valueOf((Class)type("relationship.MfFactionRelationshipType"),kind);
  if(existing!=null)result(call(relationships,"deleteRelationshipByRelationshipId",id));
  result(call(relationships,"save",construct(type("relationship.MfFactionRelationship"),id,a,b,nativeType,null)));
 }
}
