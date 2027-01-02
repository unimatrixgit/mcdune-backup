package com.dunerealms.gui;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.math.BigDecimal;
import java.util.*;

/** Pure view-model of the mission journal: story arcs, mission status, bars. The server decides everything; nothing here grants anything. */
final class JournalModel {
 private JournalModel(){}
 static final String DONE="done",READY="ready",ACTIVE="active",AVAILABLE="available",LOCKED="locked";

 record Mission(String id,String title,String arc,String status,String objective,long progress,long target,boolean canClaim,boolean canStart,
  int revision,long xp,boolean rewardConfigured,boolean money,String lockedBy,List<String> requires,boolean webOnly){
  int percent(){return target<=0?0:(int)Math.min(100,Math.floor(Math.min(progress,target)*100.0/target));}
  boolean finished(){return DONE.equals(status);}
 }
 record Arc(String id,String title,List<Mission> missions){
  int done(){int n=0;for(var m:missions)if(m.finished())n++;return n;}
  boolean complete(){return !missions.isEmpty()&&done()==missions.size();}
 }

 private static String text(JsonObject o,String key,String fallback){return o.has(key)&&!o.get(key).isJsonNull()?o.get(key).getAsString():fallback;}
 private static long number(JsonObject o,String key,long fallback){try{return o.has(key)&&!o.get(key).isJsonNull()?o.get(key).getAsLong():fallback;}catch(RuntimeException e){return fallback;}}
 private static boolean yes(JsonObject o,String key){return o.has(key)&&!o.get(key).isJsonNull()&&o.get(key).getAsBoolean();}
 private static List<String> strings(JsonObject o,String key){var out=new ArrayList<String>();if(o.has(key)&&o.get(key).isJsonArray())for(JsonElement e:o.getAsJsonArray(key))if(!e.isJsonNull())out.add(e.getAsString());return out;}

 /** A website-only objective cannot be started or claimed in game. */
 static boolean webOnly(JsonObject q){
  if(!q.has("executionRequirements")||!q.get("executionRequirements").isJsonObject())return false;
  var channel=q.getAsJsonObject("executionRequirements");return yes(channel,"website")&&!yes(channel,"minecraft");
 }
 static String status(JsonObject q){
  String state=text(q,"state","not-started");
  if("claimed".equals(state))return DONE;
  if(yes(q,"canClaim")&&number(q,"progress",0)>=number(q,"target",1))return READY;
  if("completed".equals(state))return READY;
  if("active".equals(state))return ACTIVE;
  return yes(q,"canStart")?AVAILABLE:LOCKED;
 }
 static String label(String status){return switch(status){case DONE->"Done";case READY->"Ready to claim";case ACTIVE->"Active";case AVAILABLE->"Available";default->"Locked";};}

 /** Orders an arc so a mission never precedes the missions it requires; survives cycles. */
 static List<JsonObject> order(List<JsonObject> quests){
  var byId=new LinkedHashMap<String,JsonObject>();for(var q:quests)byId.put(text(q,"id",""),q);
  var placed=new HashSet<String>();var out=new ArrayList<JsonObject>();
  for(var q:quests)place(q,byId,placed,out);return out;
 }
 private static void place(JsonObject q,Map<String,JsonObject> byId,Set<String> placed,List<JsonObject> out){
  String id=text(q,"id","");if(!placed.add(id))return;
  var parents=new ArrayList<>(strings(q,"requires"));parents.addAll(strings(q,"requiresAny"));
  for(String parent:parents){var p=byId.get(parent);if(p!=null)place(p,byId,placed,out);}
  out.add(q);
 }

 static List<Arc> arcs(JsonObject data){
  var quests=new ArrayList<JsonObject>();if(data.has("quests")&&data.get("quests").isJsonArray())for(JsonElement e:data.getAsJsonArray("quests"))if(e.isJsonObject())quests.add(e.getAsJsonObject());
  var groups=new LinkedHashMap<String,List<JsonObject>>();for(var q:quests)groups.computeIfAbsent(text(q,"branch","missions"),k->new ArrayList<>()).add(q);
  var titles=new HashMap<String,String>();if(data.has("branches")&&data.get("branches").isJsonArray())for(JsonElement e:data.getAsJsonArray("branches"))if(e.isJsonObject())titles.put(text(e.getAsJsonObject(),"id",""),text(e.getAsJsonObject(),"title",""));
  var names=new HashMap<String,String>();var states=new HashMap<String,String>();for(var q:quests){names.put(text(q,"id",""),text(q,"title",""));states.put(text(q,"id",""),text(q,"state",""));}
  var arcs=new ArrayList<Arc>();
  for(var group:groups.entrySet()){
   var missions=new ArrayList<Mission>();
   for(var q:order(group.getValue())){
    String status=status(q),lockedBy=null;
    if(LOCKED.equals(status))for(String r:strings(q,"requires"))if(names.containsKey(r)&&!"claimed".equals(states.get(r))){lockedBy="Complete "+names.get(r)+" first.";break;}
    missions.add(new Mission(text(q,"id",""),text(q,"title","Mission"),group.getKey(),status,text(q,"objective",""),Math.max(0,number(q,"progress",0)),Math.max(1,number(q,"target",1)),
     yes(q,"canClaim"),yes(q,"canStart"),(int)number(q,"revision",0),number(q,"xp",-1),yes(q,"rewardConfigured"),text(q,"metric","").endsWith("-minor"),lockedBy,strings(q,"requires"),webOnly(q)));
   }
   String title=titles.getOrDefault(group.getKey(),"");arcs.add(new Arc(group.getKey(),title.isBlank()?group.getKey().toUpperCase(Locale.ROOT):title,List.copyOf(missions)));
  }
  return arcs;
 }
 static List<Mission> all(List<Arc> arcs){var out=new ArrayList<Mission>();for(var a:arcs)out.addAll(a.missions());return out;}
 static Mission find(List<Arc> arcs,String id){if(id==null)return null;for(var m:all(arcs))if(m.id().equals(id))return m;return null;}

 /** The player's pick, else the tracked mission, else whatever needs attention first. */
 static String pick(List<Arc> arcs,String preferred,String tracked){
  if(find(arcs,preferred)!=null)return preferred;if(find(arcs,tracked)!=null)return tracked;
  for(String status:new String[]{READY,ACTIVE,AVAILABLE})for(var m:all(arcs))if(m.status().equals(status))return m.id();
  var every=all(arcs);return every.isEmpty()?null:every.get(0).id();
 }
 /** Next unfinished mission in the same arc after the given one, or null. */
 static String nextInArc(List<Arc> arcs,String id){
  for(var arc:arcs){
   int index=-1;for(int i=0;i<arc.missions().size();i++)if(arc.missions().get(i).id().equals(id))index=i;
   if(index<0)continue;
   for(int i=index+1;i<arc.missions().size();i++)if(!arc.missions().get(i).finished())return arc.missions().get(i).id();
   for(var m:arc.missions())if(!m.finished()&&!m.id().equals(id))return m.id();
   return null;
  }
  return null;
 }
 static Mission current(List<Arc> arcs,String tracked){
  var t=find(arcs,tracked);if(t!=null&&!t.finished())return t;
  for(String status:new String[]{ACTIVE,READY})for(var m:all(arcs))if(m.status().equals(status))return m;
  return null;
 }
 static Map<String,String> statuses(List<Arc> arcs){var map=new HashMap<String,String>();for(var m:all(arcs))map.put(m.id(),m.status());return map;}
 /** Missions that became ready or done since the previous snapshot. A first snapshot never announces anything. */
 static List<Mission> completions(Map<String,String> before,List<Arc> arcs){
  var out=new ArrayList<Mission>();if(before==null)return out;
  for(var m:all(arcs)){String was=before.get(m.id());if(was!=null&&!READY.equals(was)&&!DONE.equals(was)&&(READY.equals(m.status())||DONE.equals(m.status())))out.add(m);}
  return out;
 }

 static String briefing(String objective,int limit){
  String clean=objective==null?"":objective.replaceAll("\\s+"," ").trim();if(clean.isEmpty())return "Follow the objective below.";
  int end=-1;for(int i=0;i<clean.length();i++){char c=clean.charAt(i);if((c=='.'||c=='!'||c=='?')&&(i+1==clean.length()||clean.charAt(i+1)==' ')){end=i+1;break;}}
  String sentence=end>0?clean.substring(0,end):clean;
  return sentence.length()>limit?sentence.substring(0,limit-1).stripTrailing()+"…":sentence;
 }
 static String bar(long progress,long target,int width){
  long safe=Math.max(1,target);int filled=(int)Math.round(width*(double)Math.min(Math.max(0,progress),safe)/safe);filled=Math.max(0,Math.min(width,filled));
  return "▰".repeat(filled)+"▱".repeat(width-filled);
 }
 static String amount(Mission m,long value){return m.money()?BigDecimal.valueOf(value,2).toPlainString()+" DM":String.valueOf(value);}
 static String progressText(Mission m){long shown=Math.min(m.progress(),m.target());return amount(m,shown)+" / "+amount(m,m.target());}
 /** Greedy word wrap for inventory lore. */
 static List<String> wrap(String text,int width){
  var lines=new ArrayList<String>();var line=new StringBuilder();
  for(String word:(text==null?"":text).trim().split("\\s+")){if(word.isEmpty())continue;if(line.length()>0&&line.length()+1+word.length()>width){lines.add(line.toString());line.setLength(0);}if(line.length()>0)line.append(' ');line.append(word);}
  if(line.length()>0)lines.add(line.toString());return lines;
 }
}
