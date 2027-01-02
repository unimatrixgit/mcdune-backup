package com.example.dunerealms;
import java.util.*;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.entity.*;
import org.bukkit.metadata.FixedMetadataValue;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

/** Real native damage boxes along the visible body, forwarding to one health pool. */
final class WormHitboxes implements Listener,AutoCloseable {
 static final NamespacedKey TARGET=new NamespacedKey("dunerealms","worm_hitbox_target");
 private final Plugin owner;private final LivingEntity target;private final SandwormModel model;private final double size;private final List<Slime> boxes=new ArrayList<>();private final double scale;
 WormHitboxes(Plugin owner,LivingEntity target,SandwormModel model,double size){this.owner=owner;this.target=target;this.model=model;this.size=size;this.scale=Math.max(1.0,Math.min(2.0,owner.getConfig().getDouble("worm.hitbox-scale",1.35)));Bukkit.getPluginManager().registerEvents(this,owner);}
 static Entity target(Entity candidate){String id=candidate.getPersistentDataContainer().get(TARGET,PersistentDataType.STRING);if(id==null)return candidate;try{return Bukkit.getEntity(UUID.fromString(id));}catch(IllegalArgumentException invalid){return null;}}
 void tick(){
  var positions=model.surfacePositions();
  for(int i=0;i<positions.size();i++){
   var at=positions.get(i).clone().subtract(0,size*.5,0);int index=i;
   if(i>=boxes.size()){
    Slime box=at.getWorld().spawn(at,Slime.class,e->{e.setSize(Math.max(1,(int)Math.ceil((index==0?3.0:Math.max(1.4,3.0-2.1*(index-1)/13.0))*size*scale/.52)));e.setAI(false);e.setGravity(false);e.setSilent(true);e.setInvisible(true);e.setCollidable(false);e.setPersistent(false);e.setRemoveWhenFarAway(false);e.getAttribute(Attribute.MAX_HEALTH).setBaseValue(1024);e.setHealth(1024);e.getPersistentDataContainer().set(TARGET,PersistentDataType.STRING,target.getUniqueId().toString());e.setMetadata("NPC",new FixedMetadataValue(owner,true));});
    if(box==null)return;boxes.add(box);
   }else if(boxes.get(i).isValid())boxes.get(i).teleport(at);
  }
 }
 @EventHandler(priority=EventPriority.LOWEST,ignoreCancelled=true) public void damage(EntityDamageEvent event){
  if(!boxes.contains(event.getEntity()))return;event.setCancelled(true);
  if(event instanceof EntityDamageByEntityEvent hit&&target.isValid()&&!target.isDead())target.damage(hit.getDamage(),hit.getDamager());
 }
 @EventHandler public void split(SlimeSplitEvent event){if(boxes.contains(event.getEntity()))event.setCancelled(true);}
 @Override public void close(){HandlerList.unregisterAll(this);boxes.forEach(Entity::remove);boxes.clear();}
}
