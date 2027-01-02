package com.dunerealms.gui;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.Reader;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.HashMap;
import java.util.Set;

/** Themed story-arc categories over the server's quest branches. Presentation only: ids, rewards and progress are never touched. */
final class QuestCategories {
 record Category(String id,String title,String tagline,String accent,String icon,List<String> branches){}
 record Group(Category category,List<JournalModel.Arc> arcs){
  int done(){int n=0;for(var a:arcs)n+=a.done();return n;}
  int total(){int n=0;for(var a:arcs)n+=a.missions().size();return n;}
  int ready(){int n=0;for(var a:arcs)for(var m:a.missions())if(JournalModel.READY.equals(m.status()))n++;return n;}
  boolean complete(){return total()>0&&done()==total();}
 }
 static final Category OTHER=new Category("other","Other Work","Quests outside the main story arcs.","#8f7a5a","quests/other",List.of());
 static final QuestCategories NONE=new QuestCategories(List.of());
 private final List<Category> categories;
 QuestCategories(List<Category> categories){this.categories=List.copyOf(categories);}
 boolean isEmpty(){return categories.isEmpty();}
 List<Category> categories(){return categories;}

 private static String text(JsonObject o,String key){return o.has(key)&&!o.get(key).isJsonNull()?o.get(key).getAsString():"";}
 /** Parses the shared catalogue. A branch may belong to one category only. */
 static QuestCategories parse(Reader reader){
  var out=new ArrayList<Category>();var seen=new HashSet<String>();var ids=new HashSet<String>();
  for(JsonElement e:JsonParser.parseReader(reader).getAsJsonObject().getAsJsonArray("categories")){
   var o=e.getAsJsonObject();String id=text(o,"id");
   if(id.isBlank()||!ids.add(id))throw new IllegalArgumentException("Category id missing or duplicated: "+id);
   var branches=new ArrayList<String>();
   for(JsonElement b:o.getAsJsonArray("branches")){String branch=b.getAsString();if(!seen.add(branch))throw new IllegalArgumentException("Branch listed twice: "+branch);branches.add(branch);}
   out.add(new Category(id,text(o,"title"),text(o,"tagline"),text(o,"accent"),text(o,"icon"),List.copyOf(branches)));
  }
  return new QuestCategories(out);
 }

 /** Arcs regrouped by category, in catalogue order; unmapped arcs fall to the end under {@link #OTHER}. Empty categories are omitted. */
 List<Group> group(List<JournalModel.Arc> arcs){
  Map<String,JournalModel.Arc> byId=new HashMap<>();for(var a:arcs)byId.put(a.id(),a);
  Set<String> used=new HashSet<>();var groups=new ArrayList<Group>();
  for(var category:categories){
   var members=new ArrayList<JournalModel.Arc>();
   for(String branch:category.branches()){var arc=byId.get(branch);if(arc!=null&&used.add(branch))members.add(arc);}
   if(!members.isEmpty())groups.add(new Group(category,List.copyOf(members)));
  }
  var rest=new ArrayList<JournalModel.Arc>();for(var a:arcs)if(!used.contains(a.id()))rest.add(a);
  if(!rest.isEmpty())groups.add(new Group(OTHER,List.copyOf(rest)));
  return groups;
 }
}
