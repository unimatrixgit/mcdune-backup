package com.example.duneterrain;

import java.util.*;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Transformation;
import org.joml.Vector3f;
import org.joml.Quaternionf;

/** One display per animal. The native carrier retains AI, growth and hitbox. */
final class FaunaModels implements AutoCloseable {
 private static final NamespacedKey OWNER=new NamespacedKey("dunerealms","fauna_model_for");
 private final Map<UUID,ItemDisplay> displays=new HashMap<>();
 private final Map<UUID,LivingEntity> carriers=new HashMap<>();
 private final Map<UUID,Double> sizes=new HashMap<>();
 FaunaModels(Plugin plugin){}
 void reset(){var world=Bukkit.getWorld("arrakis");if(world!=null)for(var display:world.getEntitiesByClass(ItemDisplay.class))if(display.getPersistentDataContainer().has(OWNER,PersistentDataType.STRING))display.remove();}
 void track(LivingEntity carrier,String model,double size){
  UUID id=carrier.getUniqueId();ItemDisplay display=displays.get(id);
  if(display==null||!display.isValid()){
   display=carrier.getWorld().spawn(carrier.getLocation(),ItemDisplay.class,d->{d.setPersistent(false);d.setInvulnerable(true);d.setGravity(false);d.setTeleportDuration(4);d.setInterpolationDuration(4);d.setViewRange(1.25f);d.getPersistentDataContainer().set(OWNER,PersistentDataType.STRING,id.toString());var stack=new ItemStack(Material.PAPER);var meta=stack.getItemMeta();meta.setItemModel(new NamespacedKey("dunerealms","entity/"+model));stack.setItemMeta(meta);d.setItemStack(stack);d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);});
   displays.put(id,display);carriers.put(id,carrier);
  }
  carrier.setInvisible(true);
  NamespacedKey selected=new NamespacedKey("dunerealms","entity/"+model);
  var shown=display.getItemStack();var shownMeta=shown.getItemMeta();
  if(!selected.equals(shownMeta.getItemModel())){shownMeta.setItemModel(selected);shown.setItemMeta(shownMeta);display.setItemStack(shown);}
  // Living-entity ticks recalculate visibility from effects; a raw entity flag
  // alone is cleared between model updates on current Paper.
  var invisible=carrier.getPotionEffect(PotionEffectType.INVISIBILITY);if(invisible==null||invisible.getDuration()<40)carrier.addPotionEffect(new PotionEffect(PotionEffectType.INVISIBILITY,200,0,false,false,false));
  if(!Objects.equals(sizes.get(id),size)){float s=(float)size;display.setTransformation(new Transformation(new Vector3f(0,.5f*s,0),new Quaternionf(),new Vector3f(s),new Quaternionf()));sizes.put(id,size);}
  Location at=carrier.getLocation();at.setPitch(0);Location last=display.getLocation();
  if(last.distanceSquared(at)>.0001||Math.abs(last.getYaw()-at.getYaw())>.5)display.teleport(at);
 }
 void retain(Set<UUID> alive){for(UUID id:new ArrayList<>(displays.keySet()))if(!alive.contains(id))remove(id);}
 void remove(UUID id){remove(id,true);}
 void unload(UUID id){remove(id,false);}
 private void remove(UUID id,boolean reveal){ItemDisplay display=displays.remove(id);if(display!=null)display.remove();LivingEntity carrier=carriers.remove(id);if(reveal&&carrier!=null&&carrier.isValid()){carrier.removePotionEffect(PotionEffectType.INVISIBILITY);carrier.setInvisible(false);}sizes.remove(id);}
 @Override public void close(){for(UUID id:new ArrayList<>(displays.keySet()))remove(id);}
}
