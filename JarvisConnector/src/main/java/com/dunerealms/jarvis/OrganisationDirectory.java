package com.dunerealms.jarvis;

import com.google.gson.*;
import java.util.*;

/**
 * Immutable copy of the central organisation records the game needs: clan, company and protected-office rosters with
 * owner/officer/member roles, protected neutrality, parent relations, Home Blocks and active/ended wars.
 * Central JARVIS stays the authority; this is only its last valid projection. Pure data, no Bukkit types.
 */
final class OrganisationDirectory {
 record Home(UUID world,int x,int y,int z,long revision){}
 record Group(String kind,String id,String name,String tag,boolean neutral,String parentKind,String parentId,SortedMap<UUID,String> members,Home home){}
 record War(String keyId,String attackerId,String defenderId,boolean active){}

 static final OrganisationDirectory EMPTY=new OrganisationDirectory(Map.of(),Map.of(),Map.of(),List.of());
 private final Map<String,Group> clans,companies,offices;private final List<War> wars;

 private OrganisationDirectory(Map<String,Group> clans,Map<String,Group> companies,Map<String,Group> offices,List<War> wars){
  this.clans=Map.copyOf(clans);this.companies=Map.copyOf(companies);this.offices=Map.copyOf(offices);this.wars=List.copyOf(wars);
 }

 private static String str(JsonObject o,String f){JsonElement e=o==null?null:o.get(f);return e==null||e.isJsonNull()||!e.isJsonPrimitive()?"":e.getAsString();}
 private static boolean bool(JsonObject o,String f){JsonElement e=o==null?null:o.get(f);return e!=null&&e.isJsonPrimitive()&&e.getAsJsonPrimitive().isBoolean()&&e.getAsBoolean();}
 private static UUID uuid(String s,String what){try{return UUID.fromString(s);}catch(IllegalArgumentException bad){throw new IllegalArgumentException("Invalid "+what);}}

 private static Home home(JsonObject row){
  if(!row.has("homeBlock")||!row.get("homeBlock").isJsonObject())return null;
  JsonObject h=row.getAsJsonObject("homeBlock");if(!"minecraft".equals(str(h,"source")))return null;
  UUID world=uuid(str(h,"worldUuid"),"world");JsonObject p=h.getAsJsonObject("position");
  JsonElement rev=h.has("revision")?h.get("revision"):row.get("claimRevision");
  if(h.has("revision")&&row.has("claimRevision")&&(!row.get("claimRevision").isJsonPrimitive()||rev.getAsLong()!=row.get("claimRevision").getAsLong()))throw new IllegalArgumentException("Claim revisions disagree");
  return new Home(world,p.get("x").getAsInt(),p.get("y").getAsInt(),p.get("z").getAsInt(),rev==null||rev.isJsonNull()?-1:rev.getAsLong());
 }

 private static Group group(String kind,JsonObject row){
  String id=uuid(str(row,"id"),kind+" id").toString();var members=new TreeMap<UUID,String>();
  if(row.has("members")&&row.get("members").isJsonArray())for(var v:row.getAsJsonArray("members")){var m=v.getAsJsonObject();members.put(uuid(str(m,"uuid"),"member"),str(m,"role").isBlank()?"member":str(m,"role"));}
  if(row.has("managers")&&row.get("managers").isJsonArray())for(var v:row.getAsJsonArray("managers")){var m=v.getAsJsonObject();members.putIfAbsent(uuid(str(m,"uuid"),"manager"),"officer");}
  if(row.has("leader")&&row.get("leader").isJsonObject())members.put(uuid(str(row.getAsJsonObject("leader"),"uuid"),"leader"),"owner");
  JsonObject parent=row.has("parent")&&row.get("parent").isJsonObject()?row.getAsJsonObject("parent"):null;
  return new Group(kind,id,str(row,"name"),str(row,"tag"),kind.equals("protected")||bool(row,"protected"),parent==null?"":str(parent,"kind"),parent==null?"":str(parent,"id"),members,home(row));
 }

 private static Map<String,Group> read(String kind,JsonArray rows,Map<String,Group> before,Set<String> review){
  var out=new TreeMap<String,Group>();
  if(rows!=null)for(var v:rows){
   JsonObject row=v.getAsJsonObject();String life=str(row,"lifecycle"),id=uuid(str(row,"id"),kind+" id").toString();
   if(life.equals("archived")||life.equals("retired")||bool(row,"hidden"))continue;
   if(!life.equals("active")){var old=before.get(id);if(old!=null)out.put(id,old);continue;}
   if(out.put(id,group(kind,row))!=null)throw new IllegalArgumentException("Duplicate "+kind+" "+id);
  }
  for(String key:review)if(key.startsWith(kind+":")){String id=key.substring(kind.length()+1);var old=before.get(id);if(old!=null)out.putIfAbsent(id,old);}
  return out;
 }

 /** Builds the next projection from a central native-state response. Unresolved (review) records keep their previous data. */
 OrganisationDirectory next(JsonObject state){
  var review=new HashSet<String>();
  if(state.has("review")&&state.get("review").isJsonArray())for(var v:state.getAsJsonArray("review")){var r=v.getAsJsonObject();review.add(str(r,"kind")+":"+str(r,"id"));}
  var newWars=new ArrayList<War>();var keys=new HashSet<String>();
  if(state.has("wars")&&state.get("wars").isJsonArray())for(var v:state.getAsJsonArray("wars")){var w=v.getAsJsonObject();
   String key=uuid(str(w,"keyId"),"war key").toString();if(!keys.add(key))throw new IllegalStateException("Duplicate native war key");
   newWars.add(new War(key,uuid(str(w,"attackerId"),"attacker").toString(),uuid(str(w,"defenderId"),"defender").toString(),bool(w,"active")));}
  return new OrganisationDirectory(
   read("clan",state.has("clans")?state.getAsJsonArray("clans"):null,clans,review),
   read("company",state.has("companies")?state.getAsJsonArray("companies"):null,companies,review),
   read("protected",state.has("offices")?state.getAsJsonArray("offices"):null,offices,review),newWars);
 }

 Group clan(String id){return clans.get(id);}
 Group company(String id){return companies.get(id);}
 Group office(String id){return offices.get(id);}
 Collection<Group> clans(){return clans.values();}
 Collection<Group> companies(){return companies.values();}
 Collection<Group> offices(){return offices.values();}
 List<War> wars(){return wars;}
 String clanOfPlayer(UUID player){for(Group g:clans.values())if(g.members().containsKey(player))return g.id();return null;}
 String role(String clanId,UUID player){var g=clans.get(clanId);return g==null?null:g.members().get(player);}
 /** True when an active war exists between the two ids, in either direction. */
 boolean atWar(String a,String b){for(War w:wars)if(w.active()&&(w.attackerId().equals(a)&&w.defenderId().equals(b)||w.attackerId().equals(b)&&w.defenderId().equals(a)))return true;return false;}

 // ---- storage ----
 private static JsonObject json(Group g){
  var o=new JsonObject();o.addProperty("kind",g.kind());o.addProperty("id",g.id());o.addProperty("name",g.name());o.addProperty("tag",g.tag());o.addProperty("neutral",g.neutral());
  o.addProperty("parentKind",g.parentKind());o.addProperty("parentId",g.parentId());var m=new JsonObject();g.members().forEach((k,v)->m.addProperty(k.toString(),v));o.add("members",m);
  if(g.home()!=null){var h=new JsonObject();h.addProperty("world",g.home().world().toString());h.addProperty("x",g.home().x());h.addProperty("y",g.home().y());h.addProperty("z",g.home().z());h.addProperty("revision",g.home().revision());o.add("home",h);}
  return o;
 }
 private static Group read(JsonObject o){
  var members=new TreeMap<UUID,String>();o.getAsJsonObject("members").entrySet().forEach(e->members.put(UUID.fromString(e.getKey()),e.getValue().getAsString()));
  Home home=null;if(o.has("home")){var h=o.getAsJsonObject("home");home=new Home(UUID.fromString(str(h,"world")),h.get("x").getAsInt(),h.get("y").getAsInt(),h.get("z").getAsInt(),h.get("revision").getAsLong());}
  return new Group(str(o,"kind"),str(o,"id"),str(o,"name"),str(o,"tag"),bool(o,"neutral"),str(o,"parentKind"),str(o,"parentId"),members,home);
 }
 JsonObject toJson(){
  var out=new JsonObject();out.addProperty("schema",1);
  for(var set:Map.of("clans",clans,"companies",companies,"offices",offices).entrySet()){var a=new JsonArray();new TreeMap<>(set.getValue()).values().forEach(g->a.add(json(g)));out.add(set.getKey(),a);}
  var w=new JsonArray();for(War war:wars){var o=new JsonObject();o.addProperty("keyId",war.keyId());o.addProperty("attackerId",war.attackerId());o.addProperty("defenderId",war.defenderId());o.addProperty("active",war.active());w.add(o);}
  out.add("wars",w);return out;
 }
 static OrganisationDirectory fromJson(JsonObject o){
  if(o.get("schema").getAsInt()!=1)throw new IllegalArgumentException("Unsupported directory schema");
  Map<String,Map<String,Group>> sets=new HashMap<>();
  for(String key:List.of("clans","companies","offices")){var m=new TreeMap<String,Group>();for(var v:o.getAsJsonArray(key)){var g=read(v.getAsJsonObject());m.put(g.id(),g);}sets.put(key,m);}
  var wars=new ArrayList<War>();for(var v:o.getAsJsonArray("wars")){var w=v.getAsJsonObject();wars.add(new War(str(w,"keyId"),str(w,"attackerId"),str(w,"defenderId"),bool(w,"active")));}
  return new OrganisationDirectory(sets.get("clans"),sets.get("companies"),sets.get("offices"),wars);
 }
}
