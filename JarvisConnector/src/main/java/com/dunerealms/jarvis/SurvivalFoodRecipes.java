package com.dunerealms.jarvis;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import com.google.gson.*;
import org.bukkit.*;
import org.bukkit.event.*;
import org.bukkit.event.inventory.*;
import org.bukkit.event.block.CrafterCraftEvent;
import org.bukkit.event.server.ServerLoadEvent;
import org.bukkit.inventory.*;
import org.bukkit.plugin.Plugin;

/** EI owns item construction, EC owns crafting, Bukkit owns smoker fuel/timing/output. */
final class SurvivalFoodRecipes implements Listener {
 private final Plugin plugin;
 private final ItemMetadataOverlay metadata;
 private static final NamespacedKey VIALS=new NamespacedKey("dunerealms","imported_water_vials");
 SurvivalFoodRecipes(Plugin plugin,ItemMetadataOverlay metadata){this.plugin=plugin;this.metadata=metadata;Bukkit.getPluginManager().registerEvents(this,plugin);}
 static boolean lobbyProfile(Plugin plugin){
  return "lobby".equalsIgnoreCase(plugin.getConfig().getString("native.server-key",
    plugin.getDataFolder().getAbsoluteFile().getParentFile().getParentFile().getName()));
 }
 @EventHandler(priority=EventPriority.HIGHEST) public void loaded(ServerLoadEvent event){
  try(var stream=plugin.getResource("survival-food-recipes.json")){
   if(stream==null)throw new IOException("Missing smoker projection policy");
   var policy=JsonParser.parseReader(new InputStreamReader(stream,StandardCharsets.UTF_8)).getAsJsonObject();if(policy.get("version").getAsInt()!=1)throw new IOException("Unsupported food policy");
   boolean lobby=lobbyProfile(plugin);
   for(var element:policy.getAsJsonArray("smoker")){
    var spec=element.getAsJsonObject();String id=spec.get("id").getAsString();var key=new NamespacedKey("dunerealms",id);int amount=spec.get("amount").getAsInt();if(amount<1||amount>64)throw new IOException("Invalid smoker quantity");
    if(lobby&&id.equals("chukka_cooked_meat")){Bukkit.removeRecipe(key);continue;}
    ItemStack result=nativeItem(spec.get("result").getAsString());result.setAmount(amount);metadata.stamp(result);
    var variants=new ArrayList<ItemStack>();
    for(ItemStack input:List.of(nativeItem(spec.get("input").getAsString()),Bukkit.getItemFactory().createItemStack(spec.get("inputCommand").getAsString()))){
     variants.add(input.clone());var stamped=input.clone();metadata.stamp(stamped);variants.add(stamped);
     for(String world:PlanetItemArtwork.recipeOrigins()){var created=input.clone();ItemOrigin.created(created,world);metadata.stamp(created);variants.add(created);}
    }
    Bukkit.removeRecipe(key);if(!Bukkit.addRecipe(new SmokingRecipe(key,result,new RecipeChoice.ExactChoice(variants),.35f,100)))throw new IOException("Native smoker recipe rejected: "+id);
   }
   plugin.getLogger().info("Survival food smoker recipes registered; native fuel, hoppers and shift extraction retained.");
   RegionalCooking.start(plugin,metadata,this);
   new NativeLeafDecay(plugin);
   if(lobby){Bukkit.removeRecipe(VIALS);return;}
   var vials=nativeItem("jerboa_water_vial");metadata.stamp(vials);vials.setAmount(6);
   Bukkit.removeRecipe(VIALS);var imported=new ShapelessRecipe(VIALS,vials);imported.addIngredient(Material.WATER_BUCKET);if(!Bukkit.addRecipe(imported))throw new IOException("Imported water recipe rejected");
  }catch(IOException|ReflectiveOperationException|RuntimeException failure){throw new IllegalStateException("Survival food recipe projection unavailable",failure);}
 }
 ItemStack nativeItem(String id)throws ReflectiveOperationException{
  Plugin score=Bukkit.getPluginManager().getPlugin("SCore");if(score==null||!score.isEnabled())throw new ReflectiveOperationException("Native item engine unavailable");var loader=score.getClass().getClassLoader();
  Object manager=loader.loadClass("com.ssomar.score.api.executableitems.ExecutableItemsAPI").getMethod("getExecutableItemsManager").invoke(null);
  var api=loader.loadClass("com.ssomar.score.api.executableitems.config.ExecutableItemsManagerInterface");var definition=(Optional<?>)api.getMethod("getExecutableItem",String.class).invoke(manager,id);if(definition.isEmpty())throw new ReflectiveOperationException("Missing native food: "+id);
  return (ItemStack)loader.loadClass("com.ssomar.score.api.executableitems.config.ExecutableItemInterface").getMethod("buildItem",int.class,Optional.class,Optional.class).invoke(definition.get(),1,Optional.empty(),Optional.empty());
 }
 private static boolean spiceRecipe(Recipe recipe){if(!(recipe instanceof Keyed keyed)||!keyed.getKey().getNamespace().equals("executablecrafting"))return false;return Set.of("spice_paste","spice_paste_smuggled","spice_dough","spice_dough_smuggled","weirding_module","weirding_module_smuggled","dunesponge","dunesponge_smuggled").contains(keyed.getKey().getKey());}
 static boolean hasRealSpice(ItemStack[] ingredients){return Arrays.stream(ingredients).anyMatch(item->ExchangeInventory.saleSpice(item,"guild")||ExchangeInventory.saleSpice(item,"smuggler"));}
 private static boolean importedRecipe(Recipe recipe){return recipe instanceof Keyed keyed&&VIALS.equals(keyed.getKey());}
 private static boolean importedWater(ItemStack[] ingredients){return Arrays.stream(ingredients).anyMatch(item->item!=null&&item.getType()==Material.WATER_BUCKET&&ArrakisBrewing.imported(item)&&item.hasItemMeta()&&!item.getItemMeta().getPersistentDataContainer().has(new NamespacedKey("executableitems","ei-id"))&&!item.getItemMeta().getPersistentDataContainer().has(new NamespacedKey("dunerealms","finite_arrakis_water")));}
 static boolean desertSalad(ItemStack item) {
  if(item==null || item.getType()!=Material.DRIED_KELP || !item.hasItemMeta()) return false;
  var tags=item.getItemMeta().getPersistentDataContainer();
  var string=org.bukkit.persistence.PersistentDataType.STRING;
  return !tags.has(new NamespacedKey("dunerealms","preview_only"))
      && "cabbage".equals(tags.get(RegionalFoodItem.FOOD_ID,string))
      && "cabbage".equals(tags.get(RegionalFoodItem.ENGINE_ID,string))
      && "arrakis".equals(tags.get(ItemOrigin.WORLD,string));
 }
 static boolean valid(Recipe recipe,ItemStack[] ingredients,String world){
  if (spiceRecipe(recipe) && recipe instanceof Keyed k && Set.of("spice_paste","spice_paste_smuggled").contains(k.getKey().getKey())
      && ArrakisBrewing.arrakis(world) && Arrays.stream(ingredients).noneMatch(SurvivalFoodRecipes::desertSalad)) return false;
  return (!spiceRecipe(recipe)||hasRealSpice(ingredients))&&(!importedRecipe(recipe)||(ArrakisBrewing.arrakis(world)&&importedWater(ingredients)));}
 @EventHandler(priority=EventPriority.HIGHEST) public void prepare(PrepareItemCraftEvent event){var location=event.getInventory().getLocation();String world=location!=null?location.getWorld().getName():event.getView().getPlayer().getWorld().getName();if(!valid(event.getRecipe(),event.getInventory().getMatrix(),world))event.getInventory().setResult(null);}
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void craft(CraftItemEvent event){if(!valid(event.getRecipe(),event.getInventory().getMatrix(),event.getWhoClicked().getWorld().getName()))event.setCancelled(true);}
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void automated(CrafterCraftEvent event){if((spiceRecipe(event.getRecipe())||importedRecipe(event.getRecipe()))&&(!(event.getBlock().getState() instanceof org.bukkit.block.Crafter crafter)||!valid(event.getRecipe(),crafter.getInventory().getContents(),event.getBlock().getWorld().getName())))event.setCancelled(true);}
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void waterOrigin(org.bukkit.event.player.PlayerBucketFillEvent event){var result=event.getItemStack();if(result!=null&&result.getType()==Material.WATER_BUCKET&&!ArrakisBrewing.arrakis(event.getPlayer().getWorld().getName())){ItemOrigin.created(result,event.getPlayer().getWorld().getName());metadata.stamp(result);event.setItemStack(result);}}
}
