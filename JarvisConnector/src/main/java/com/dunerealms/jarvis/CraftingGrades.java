package com.dunerealms.jarvis;

import java.util.*;

/** Canonical material grades, never per-craft provenance: equal materials keep stacking. */
final class CraftingGrades {
 record Recipe(String result,List<Set<String>> ingredients){}
 static Map<String,Integer> resolve(Map<String,Integer> nativeMarks,Map<String,Integer> fixed,List<Recipe> recipes){
  Set<String> outputs=new HashSet<>();for(var recipe:recipes)outputs.add(recipe.result());
  Map<String,Integer> marks=new HashMap<>(fixed);
  nativeMarks.forEach((material,mark)->{if(!outputs.contains(material))marks.putIfAbsent(material,mark);});
  boolean changed;
  do{
   changed=false;
   for(var recipe:recipes){
    if(fixed.containsKey(recipe.result())||recipe.ingredients().isEmpty())continue;
    int highest=-1;boolean ready=true;
    for(var choices:recipe.ingredients()){
     int lowest=15;
     for(String choice:choices)if(!choice.equals(recipe.result())&&marks.containsKey(choice))lowest=Math.min(lowest,marks.get(choice));
     if(lowest==15){ready=false;break;}highest=Math.max(highest,lowest);
    }
    if(!ready)continue;
    int next=Math.min(14,highest+1),old=marks.getOrDefault(recipe.result(),15);
    if(next<old){marks.put(recipe.result(),next);changed=true;}
   }
  }while(changed);
  // A cycle without any obtainable base material is not an upgrade source.
  nativeMarks.forEach(marks::putIfAbsent);return Map.copyOf(marks);
 }
 static String quality(int mark){return List.of("common","uncommon","rare","very_rare","legendary").get(mark/3);}
}
