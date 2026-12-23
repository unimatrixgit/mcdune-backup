package com.dunerealms.jarvis;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import com.google.gson.JsonParser;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.Set;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

final class PlanetItemArtwork {
 private static final Set<Material> CUBE_ITEMS=loadCubeItems();
 private static final Map<String,String> PROFILES=loadProfiles();
 private static final List<String> RECIPE_ORIGINS=PROFILES.keySet().stream().sorted().toList();

 private PlanetItemArtwork(){}

 private static Set<Material> loadCubeItems(){
  var input=PlanetItemArtwork.class.getResourceAsStream("/planet-cube-items.txt");
  if(input==null)throw new IllegalStateException("Missing planet-cube-items.txt");
  try(var reader=new BufferedReader(new InputStreamReader(input,StandardCharsets.UTF_8))){
   return reader.lines().map(String::trim).filter(line->!line.isEmpty())
    .map(line->Material.valueOf(line.toUpperCase(Locale.ROOT))).collect(Collectors.toUnmodifiableSet());
  }catch(IOException failure){throw new UncheckedIOException(failure);}
 }

 static void apply(Material material,ItemMeta meta,boolean enabled){
  var model=meta.getItemModel();
  boolean managed=model!=null&&model.getNamespace().equals("dunerealms")&&model.getKey().startsWith("planets/");
  if(model!=null&&!managed)return;
  String origin=meta.getPersistentDataContainer().get(ItemOrigin.WORLD,PersistentDataType.STRING);
  String profile=profile(origin);
  if(enabled&&profile!=null&&CUBE_ITEMS.contains(material)){
   meta.setItemModel(new NamespacedKey("dunerealms","planets/"+profile+"/"+material.name().toLowerCase(Locale.ROOT)));
  }else if(managed){
   meta.setItemModel(null);
  }
 }

 static List<String> recipeOrigins(){return RECIPE_ORIGINS;}

 static String profile(String origin){
  return origin==null?null:PROFILES.get(origin);
 }

 private static Map<String,String> loadProfiles(){
  var input=PlanetItemArtwork.class.getResourceAsStream("/planet-item-profiles.json");
  if(input==null)throw new IllegalStateException("Missing planet-item-profiles.json");
  try(var reader=new InputStreamReader(input,StandardCharsets.UTF_8)){
   var profiles=JsonParser.parseReader(reader).getAsJsonObject();
   var aliases=new HashMap<String,String>();
   for(var entry:profiles.entrySet()){
    register(aliases,entry.getKey(),entry.getKey());
    for(var alias:entry.getValue().getAsJsonObject().getAsJsonArray("aliases"))
     register(aliases,alias.getAsString(),entry.getKey());
   }
   // Stable IDs written by older servers remain valid on existing items.
   register(aliases,"lobby","guild");
   register(aliases,"giedi-prime","giedi_prime");
   register(aliases,"sigma-draconis-iv","sigma_draconis_iv");
   register(aliases,"sigmadraken-iv","sigma_draconis_iv");
   return Map.copyOf(aliases);
  }catch(IOException failure){throw new UncheckedIOException(failure);}
 }

 private static void register(Map<String,String> aliases,String alias,String profile){
  String previous=aliases.putIfAbsent(alias,profile);
  if(previous!=null&&!previous.equals(profile))
   throw new IllegalStateException("Conflicting planet artwork alias: "+alias);
 }
}
