package com.dunerealms.jarvis;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Crafting is matched natively first; this plugin only verifies afterwards. If one recipe's native match also accepts the items of
 *  another recipe, vanilla may pick it and the result is blanked. Plain ingredients match unmodified stacks only, so this must never happen. */
class RecipeShadowTest {
 private record Row(String id,Set<String> worlds,List<String> ingredients){}
 private static List<String> expand(JsonArray inputs){
  var list=new ArrayList<String>();
  for(JsonElement e:inputs){var o=e.getAsJsonObject();for(int n=0;n<o.get("amount").getAsInt();n++)list.add(o.get("id").getAsString());}
  return list;
 }
 private static Set<String> worlds(com.google.gson.JsonObject row,String field){
  var set=new HashSet<String>();var value=row.get(field);
  if(value.isJsonArray())value.getAsJsonArray().forEach(w->set.add(w.getAsString()));else set.add(value.getAsString());
  return set;
 }
 private static List<Row> craftRows(com.google.gson.JsonObject doc){
  var rows=new ArrayList<Row>();
  for(JsonElement e:doc.getAsJsonArray("items")){var o=e.getAsJsonObject();
   if(o.get("station").getAsString().equals("craft"))rows.add(new Row(o.get("id").getAsString(),worlds(o,o.has("productionWorlds")?"productionWorlds":"world"),expand(o.getAsJsonArray("inputs"))));}
  for(JsonElement e:doc.getAsJsonArray("additionalRecipes")){var o=e.getAsJsonObject();
   if(o.get("station").getAsString().equals("craft"))rows.add(new Row(o.get("id").getAsString(),worlds(o,"worlds"),expand(o.getAsJsonArray("inputs"))));}
  return rows;
 }
 /** Native choice of one ingredient slot: a plain vanilla slot takes only a plain stack, a custom slot only that exact custom item. */
 static boolean accepts(String slot,String item,Map<String,String> materials){
  if(slot.startsWith("minecraft:"))return item.equals(slot);
  return slot.equals(item);
 }
 private static boolean matches(List<String> slots,List<String> items,int at,int used,Map<String,String> materials){
  if(at==slots.size())return true;
  for(int i=0;i<items.size();i++)
   if((used>>i&1)==0&&accepts(slots.get(at),items.get(i),materials)&&matches(slots,items,at+1,used|1<<i,materials))return true;
  return false;
 }
 @Test void noCraftingRecipeNativelyAcceptsTheIngredientsOfAnother(){
  com.google.gson.JsonObject doc;
  try(var stream=getClass().getClassLoader().getResourceAsStream("regional-cooking.json")){
   doc=JsonParser.parseReader(new InputStreamReader(stream)).getAsJsonObject();
  }catch(Exception e){throw new AssertionError(e);}
  var materials=new HashMap<String,String>();
  for(JsonElement e:doc.getAsJsonArray("items")){var o=e.getAsJsonObject();materials.put(o.get("id").getAsString(),o.get("material").getAsString());}
  var rows=craftRows(doc);var clashes=new ArrayList<String>();
  for(Row a:rows)for(Row b:rows){
   if(a==b||Collections.disjoint(a.worlds(),b.worlds())||a.ingredients().size()!=b.ingredients().size())continue;
   var sa=new ArrayList<>(a.ingredients());var sb=new ArrayList<>(b.ingredients());Collections.sort(sa);Collections.sort(sb);
   if(sa.equals(sb)){clashes.add(a.id()+" repeats the ingredients of "+b.id());continue;}
   if(matches(a.ingredients(),b.ingredients(),0,0,materials))clashes.add(a.id()+" shadows "+b.id());
  }
  assertEquals(List.of(),clashes);
 }
 @Test void plainSlotsDoNotAcceptCustomItemsOfTheSameMaterial(){
  var materials=Map.of("wine_yeast","sugar");
  assertFalse(accepts("minecraft:sugar","wine_yeast",materials));
  assertTrue(accepts("minecraft:sugar","minecraft:sugar",materials));
  assertTrue(accepts("wine_yeast","wine_yeast",materials));
 }
}
