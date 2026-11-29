package com.dunerealms.menus;
import java.nio.file.*;
import java.util.*;
import java.util.jar.JarFile;
import com.google.gson.*;
import org.bukkit.inventory.ItemStack;
/** Local, cached references to the exact central-pack item artwork; never invents a quality or model. */
final class MenuArt {
 private final DuneMenusPlugin plugin;
 private final Map<String,String> paths=new HashMap<>();
 MenuArt(DuneMenusPlugin plugin){this.plugin=plugin;}
 void prepare(Path root)throws Exception{
  try(var jar=new JarFile(Path.of(plugin.getClass().getProtectionDomain().getCodeSource().getLocation().toURI()).toFile())){
   var entries=jar.entries();while(entries.hasMoreElements()){
    var entry=entries.nextElement();String name=entry.getName();if(entry.isDirectory()||!name.startsWith("menu-art/"))continue;
    String relative=name.substring(9);if(!relative.endsWith(".png"))continue;
    Path target=root.resolve(relative).normalize();if(!target.startsWith(root.normalize()))throw new IllegalArgumentException("Invalid artwork path");
    Files.createDirectories(target.getParent());try(var in=jar.getInputStream(entry)){Files.copy(in,target,StandardCopyOption.REPLACE_EXISTING);}
   }
  }
 }
 String image(ItemStack item){
  if(item==null||item.getType().isAir())return "";
  var meta=item.getItemMeta();String key=meta!=null&&meta.hasItemModel()?meta.getItemModel().toString():"minecraft:"+item.getType().name().toLowerCase(Locale.ROOT);
  return paths.computeIfAbsent(key,this::resolve);
 }
 private String resolve(String key){
  if(!key.matches("[a-z0-9_]+:[a-z0-9_/.-]+")||key.contains(".."))return "";
  String[] id=key.split(":",2);
  if(id[0].equals("minecraft")){String icon=exists("pack/assets/minecraft/textures/item/"+id[1]+".png");return icon.isEmpty()?exists("pack/assets/minecraft/textures/block/"+id[1]+".png"):icon;}
  try{
   JsonObject definition=json("pack/assets/"+id[0]+"/items/"+id[1]+".json");if(definition==null)return "";
   var model=definition.getAsJsonObject("model");if(model==null||!model.get("type").getAsString().equals("minecraft:model"))return "";
   String[] ref=model.get("model").getAsString().split(":",2);if(ref.length!=2)return "";
   var data=json("pack/assets/"+ref[0]+"/models/"+ref[1]+".json");if(data==null||!data.has("textures"))return "";
   var textures=data.getAsJsonObject("textures");if(!textures.has("layer0"))return "";
   String[] texture=textures.get("layer0").getAsString().split(":",2);return texture.length==2?exists("pack/assets/"+texture[0]+"/textures/"+texture[1]+".png"):"";
  }catch(RuntimeException invalid){return "";}
 }
 private String exists(String path){if(path.contains("..")||!path.matches("[a-zA-Z0-9_/.-]+"))return "";try(var input=plugin.getResource("menu-art/"+path)){return input==null?"":path;}catch(java.io.IOException failure){return "";}}
 private JsonObject json(String path){if(path.contains(".."))return null;try(var input=plugin.getResource("menu-art/"+path)){return input==null?null:JsonParser.parseReader(new java.io.InputStreamReader(input,java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();}catch(Exception failure){return null;}}
}
