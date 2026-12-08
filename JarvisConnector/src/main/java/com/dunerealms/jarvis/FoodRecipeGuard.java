package com.dunerealms.jarvis;

import com.google.gson.JsonParser;
import io.papermc.paper.event.server.ServerResourcesReloadedEvent;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.bukkit.*;
import org.bukkit.block.Crafter;
import org.bukkit.block.Furnace;
import org.bukkit.event.*;
import org.bukkit.event.block.BlockCookEvent;
import org.bukkit.event.block.CrafterCraftEvent;
import org.bukkit.event.inventory.*;
import org.bukkit.inventory.*;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

/** Custom foods may use vanilla carriers, but never vanilla fallback recipes. */
final class FoodRecipeGuard implements Listener {
 private static final NamespacedKey FOOD=new NamespacedKey("dunerealms","regional_food"),EI=new NamespacedKey("executableitems","ei-id"),LEGACY=new NamespacedKey("dunerealms","item");
 private final Set<String> foods;
 private final Map<String,Set<String>> regionalWorlds;
 private final Map<Material,List<NamespacedKey>> cookingKeys=new EnumMap<>(Material.class);
 FoodRecipeGuard(Set<String> foods,Map<String,Set<String>> worlds){this.foods=Set.copyOf(foods);regionalWorlds=Map.copyOf(worlds);}
 static void start(Plugin plugin){
  var ids=new HashSet<String>();var worlds=new HashMap<String,Set<String>>();
  try(var stream=Objects.requireNonNull(plugin.getResource("regional-cooking.json"));var reader=new InputStreamReader(stream,StandardCharsets.UTF_8)){
   var catalogue=JsonParser.parseReader(reader).getAsJsonObject();
   for(var e:catalogue.getAsJsonArray("items")){
    var row=e.getAsJsonObject();String id=row.get("id").getAsString();ids.add(id);
    var productionWorlds=new LinkedHashSet<String>();
    if(row.has("productionWorlds"))row.getAsJsonArray("productionWorlds").forEach(world->productionWorlds.add(world.getAsString()));
    else productionWorlds.add(row.get("world").getAsString());
    worlds.put(id,Set.copyOf(productionWorlds));
    for(var input:row.getAsJsonArray("inputs")){String key=input.getAsJsonObject().get("id").getAsString();if(!key.startsWith("minecraft:"))ids.add(key);}
   }
  }catch(Exception e){throw new IllegalStateException("Food recipe protection catalogue unavailable",e);}
  try(var stream=Objects.requireNonNull(plugin.getResource("survival-food-recipes.json"));var reader=new InputStreamReader(stream,StandardCharsets.UTF_8)){
   for(var e:JsonParser.parseReader(reader).getAsJsonObject().getAsJsonArray("smoker")){
    var row=e.getAsJsonObject();ids.add(row.get("input").getAsString());ids.add(row.get("result").getAsString());
   }
  }catch(Exception e){throw new IllegalStateException("Legacy food recipe protection catalogue unavailable",e);}
  var guard=new FoodRecipeGuard(ids,worlds);guard.refreshRecipes();
  Bukkit.getPluginManager().registerEvents(guard,plugin);
  Bukkit.getScheduler().runTask(plugin,guard::refreshRecipes);
  plugin.getLogger().info("Custom food recipe fallback protection ready; "+worlds.size()+" regional products");
 }
 private String value(ItemStack item,NamespacedKey key){return item.getItemMeta().getPersistentDataContainer().get(key,PersistentDataType.STRING);}
 private static boolean contains(Set<String> ids,String id){return id!=null&&ids.contains(id);}
 boolean protectedFood(ItemStack item){return item!=null&&!item.isEmpty()&&item.hasItemMeta()&&(value(item,FOOD)!=null||contains(foods,value(item,EI))||contains(foods,value(item,LEGACY)));}
 boolean regionalFood(ItemStack item){return item!=null&&!item.isEmpty()&&item.hasItemMeta()&&(contains(regionalWorlds.keySet(),value(item,FOOD))||contains(regionalWorlds.keySet(),value(item,EI)));}
 private static boolean vanilla(Recipe recipe){return recipe instanceof Keyed k&&k.getKey().getNamespace().equals("minecraft");}
 boolean cookingAllowed(Recipe recipe,World world){
  if(!(recipe instanceof CookingRecipe<?> cooking)||vanilla(recipe))return false;
  Set<String> required=cooking.getKey().getNamespace().equals("dunerealms")?regionalWorlds.get(cooking.getKey().getKey()):null;
  return required==null||world!=null&&world.getEnvironment()==World.Environment.NORMAL&&required.contains(world.getName());
 }
 boolean vanillaCraft(Recipe recipe,ItemStack[] matrix){return vanilla(recipe)&&Arrays.stream(matrix).anyMatch(this::protectedFood);}
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void cook(BlockCookEvent event){
  if(protectedFood(event.getSource())&&!cookingAllowed(event.getRecipe(),event.getBlock().getWorld()))event.setCancelled(true);
 }
 private static boolean appliance(Material type,CookingRecipe<?> recipe){
  return type==Material.FURNACE&&recipe instanceof FurnaceRecipe||type==Material.SMOKER&&recipe instanceof SmokingRecipe||type==Material.BLAST_FURNACE&&recipe instanceof BlastingRecipe;
 }
 void refreshRecipes(){
  var indexed=new EnumMap<Material,List<NamespacedKey>>(Material.class);var recipes=Bukkit.recipeIterator();
  while(recipes.hasNext()){
   var recipe=recipes.next();if(!(recipe instanceof CookingRecipe<?> cooking)||vanilla(recipe))continue;
   for(Material appliance:List.of(Material.FURNACE,Material.SMOKER,Material.BLAST_FURNACE))
    if(appliance(appliance,cooking))indexed.computeIfAbsent(appliance,k->new ArrayList<>()).add(cooking.getKey());
  }
  cookingKeys.clear();cookingKeys.putAll(indexed);
 }
 @EventHandler(priority=EventPriority.MONITOR) public void reloaded(ServerResourcesReloadedEvent event){refreshRecipes();}
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void burn(FurnaceBurnEvent event){
  if(!(event.getBlock().getState()instanceof Furnace furnace))return;
  ItemStack source=furnace.getInventory().getSmelting();if(!protectedFood(source))return;
  for(NamespacedKey key:cookingKeys.getOrDefault(event.getBlock().getType(),List.of())){
   Recipe recipe=Bukkit.getRecipe(key);
   if(recipe instanceof CookingRecipe<?> cooking&&appliance(event.getBlock().getType(),cooking)&&cookingAllowed(recipe,event.getBlock().getWorld())&&cooking.getInputChoice().test(source))return;
  }
  event.setCancelled(true);
 }
 @EventHandler(priority=EventPriority.HIGHEST) public void prepare(PrepareItemCraftEvent event){if(vanillaCraft(event.getRecipe(),event.getInventory().getMatrix()))event.getInventory().setResult(null);}
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void take(CraftItemEvent event){if(vanillaCraft(event.getRecipe(),event.getInventory().getMatrix()))event.setCancelled(true);}
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void automate(CrafterCraftEvent event){if(event.getBlock().getState()instanceof Crafter crafter&&vanillaCraft(event.getRecipe(),crafter.getInventory().getContents()))event.setCancelled(true);}
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void brew(BrewEvent event){
  if(CoffeeBrewing.authorized(event))return;
  var inventory=event.getContents();
  // Ordinary brewing still refuses regional ingredients and bottles.
  for(int slot=0;slot<4;slot++)if(regionalFood(inventory.getItem(slot))){event.setCancelled(true);return;}
  for(int slot=0;slot<3;slot++){
   ItemStack input=inventory.getItem(slot);
   if(!RegionalCooking.plainWater(input))continue;
   if(input.getAmount()>1){event.setCancelled(true);return;}
   if(slot>=event.getResults().size())continue;
   ItemStack result=event.getResults().get(slot);
   if(result!=null&&!result.isEmpty()&&!RegionalCooking.plainWater(result)){
    var replacement=result.clone();
    replacement.resetData(io.papermc.paper.datacomponent.DataComponentTypes.MAX_STACK_SIZE);
    event.getResults().set(slot,replacement);
   }
  }
  ItemStack ingredient=inventory.getIngredient();
  if(protectedFood(ingredient)&&!ArrakisBrewing.spice(ingredient))event.setCancelled(true);
 }
}
