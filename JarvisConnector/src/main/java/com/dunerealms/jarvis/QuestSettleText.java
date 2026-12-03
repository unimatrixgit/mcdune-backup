package com.dunerealms.jarvis;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;

/** Wording for the login quest payout. The website decides what is paid; this only reports it. */
final class QuestSettleText {
 private static final int SHOWN=8;
 private QuestSettleText(){}
 /** Quest titles come from the central catalogue; strip anything that could add colour or markup anyway. */
 static String clean(String title){String text=title==null?"":title.replaceAll("[§&<>\\p{Cntrl}]","").strip();return text.isEmpty()?"A mission":text.substring(0,Math.min(48,text.length()));}
 static List<String> lines(JsonObject response){
  var out=new ArrayList<String>();if(response==null||!response.has("settled")||!response.get("settled").isJsonArray())return out;
  var settled=response.getAsJsonArray("settled");int failed=response.has("failed")&&!response.get("failed").isJsonNull()?response.get("failed").getAsInt():0;
  if(settled.isEmpty()){if(failed>0)out.add("J.A.R.V.I.S. · Some mission rewards could not be paid yet. They will be retried at your next login.");return out;}
  out.add("J.A.R.V.I.S. · "+settled.size()+(settled.size()==1?" mission was":" missions were")+" completed while you were away and paid:");
  int shown=0;for(JsonElement e:settled){if(shown==SHOWN)break;var q=e.getAsJsonObject();
   String xp=q.has("xp")&&!q.get("xp").isJsonNull()?" (+"+q.get("xp").getAsLong()+" "+(q.has("kind")&&"pol".equals(q.get("kind").getAsString())?"reputation":"XP")+")":"";
   out.add(" • "+clean(q.has("title")?q.get("title").getAsString():null)+xp);shown++;}
  if(settled.size()>SHOWN)out.add(" • …and "+(settled.size()-SHOWN)+" more");
  if(failed>0)out.add("Some other rewards will be retried at your next login.");
  return out;
 }
}
