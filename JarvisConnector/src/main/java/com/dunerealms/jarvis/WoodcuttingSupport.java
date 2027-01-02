package com.dunerealms.jarvis;
import java.util.*;
import org.bukkit.*;
import org.bukkit.event.*;
import org.bukkit.inventory.*;
import org.bukkit.plugin.Plugin;

/** Complete missing native WoodCutting recipes without replacing its existing recipes. */
final class WoodcuttingSupport implements Listener {
 private final Plugin plugin;
 WoodcuttingSupport(Plugin plugin){this.plugin=plugin;Bukkit.getPluginManager().registerEvents(this,plugin);}
 @EventHandler(priority=EventPriority.LOWEST) public void loaded(org.bukkit.event.server.ServerLoadEvent event){
  boolean woodCutting=Bukkit.getPluginManager().isPluginEnabled("wood_cutting");
  Set<String> existing=new HashSet<>();var iterator=Bukkit.recipeIterator();
  while(iterator.hasNext())if(iterator.next() instanceof StonecuttingRecipe recipe&&recipe.getInputChoice() instanceof RecipeChoice.MaterialChoice input)for(Material source:input.getChoices())existing.add(source+":"+recipe.getResult().getType());
  Map<String,Integer> counts=new LinkedHashMap<>();counts.put("PLANKS",4);counts.put("STAIRS",4);counts.put("SLAB",8);counts.put("FENCE",3);counts.put("FENCE_GATE",1);counts.put("DOOR",2);counts.put("TRAPDOOR",2);counts.put("PRESSURE_PLATE",2);counts.put("BUTTON",4);counts.put("SIGN",2);counts.put("CHEST",1);counts.put("BARREL",1);
  int added=0;
  for(String wood:List.of("OAK","SPRUCE","BIRCH","JUNGLE","ACACIA","DARK_OAK","MANGROVE","CHERRY","PALE_OAK","CRIMSON","WARPED","BAMBOO")){
   String[] suffixes=wood.equals("BAMBOO")?new String[]{"BLOCK"}:wood.equals("CRIMSON")||wood.equals("WARPED")?new String[]{"STEM","HYPHAE"}:new String[]{"LOG","WOOD"};
   for(String suffix:suffixes)for(String prefix:List.of("","STRIPPED_")){
    Material source=Material.matchMaterial(prefix+wood+"_"+suffix);if(source==null)continue;
    for(var output:counts.entrySet()){
     boolean storage=output.getKey().equals("CHEST")||output.getKey().equals("BARREL");
     if(!woodCutting&&!storage)continue;
     Material target=storage?Material.valueOf(output.getKey()):Material.matchMaterial(wood+"_"+output.getKey());if(target==null||existing.contains(source+":"+target))continue;
     int count=wood.equals("BAMBOO")?Math.max(1,output.getValue()/2):output.getValue();
     var key=new NamespacedKey("dunerealms","woodcutting/"+source.name().toLowerCase(Locale.ROOT)+"/"+target.name().toLowerCase(Locale.ROOT));
     if(Bukkit.getRecipe(key)==null&&Bukkit.addRecipe(new StonecuttingRecipe(key,new ItemStack(target,count),source))){existing.add(source+":"+target);added++;}
    }
   }
  }
  plugin.getLogger().info("WoodCutting native recipe complements registered: "+added);
 }
}
