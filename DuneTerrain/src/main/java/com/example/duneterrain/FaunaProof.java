package com.example.duneterrain;

import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import java.util.UUID;

/** Bridges actual animal events to the existing durable native quest receipt queue. */
final class FaunaProof {
 private FaunaProof(){}
 static void record(Player actor,String species,String action,LivingEntity entity){
  if(actor==null||entity==null)return;
  var translator=Bukkit.getPluginManager().getPlugin("JarvisTranslator");
  if(translator==null||!translator.isEnabled())return;
  try{translator.getClass().getMethod("recordFaunaActivity",Player.class,String.class,String.class,LivingEntity.class).invoke(translator,actor,species,action,entity);}
  catch(ReflectiveOperationException failure){translator.getLogger().warning("Fauna quest receipt unavailable: "+species+"/"+action);}
 }
 static void milestone(Player actor,String kind,UUID reference){if(actor==null||reference==null)return;var translator=Bukkit.getPluginManager().getPlugin("JarvisTranslator");if(translator==null||!translator.isEnabled())return;try{translator.getClass().getMethod("recordHusbandryActivity",Player.class,String.class,UUID.class,int.class).invoke(translator,actor,kind,reference,1);}catch(ReflectiveOperationException failure){translator.getLogger().warning("Husbandry receipt unavailable: "+kind);}}
 static void markDrop(ItemStack stack,UUID reference){if(Bukkit.getServer()==null)return;var translator=Bukkit.getPluginManager().getPlugin("JarvisTranslator");if(!(translator instanceof org.bukkit.plugin.java.JavaPlugin p)||!p.isEnabled()||!p.getConfig().getBoolean("fauna-quest-observations-enabled",false))return;var meta=stack.getItemMeta();if(meta==null)return;meta.getPersistentDataContainer().set(new NamespacedKey("dunerealms","fauna_collect_source"),PersistentDataType.STRING,reference.toString());stack.setItemMeta(meta);}
}
