package com.dunerealms.desert;

import java.util.*;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.*;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.*;
import net.kyori.adventure.text.Component;

public final class Desert extends JavaPlugin implements Listener {
    static final NamespacedKey DEVICE=new NamespacedKey("dunerealms","stone_burner");
    static final NamespacedKey FLASH=new NamespacedKey("dunerealms","stone_blind_until");
    private Radar radar;
    private Carryall carryall;
    private static boolean arrakis(Player p){return p.getWorld().getName().equalsIgnoreCase("arrakis");}
    @Override public void onEnable(){
        if(Bukkit.getWorld("arrakis")==null)return;
        carryall=new Carryall(this);
        Bukkit.getPluginManager().registerEvents(new Deathstill(this),this);
        var item=new ItemStack(Material.ECHO_SHARD);
        item.editMeta(m->{
            m.displayName(Component.text("Stone Burner"));
            m.lore(List.of(Component.text("Arrakis • sneak and right-click air"),
                Component.text("5s warning • 24 blocks • 20s blindness"),
                Component.text("Take cover behind solid blocks.")));
            m.setEnchantmentGlintOverride(true);
            m.getPersistentDataContainer().set(DEVICE,PersistentDataType.BYTE,(byte)1);
        });
        var recipe=new ShapedRecipe(DEVICE,item);
        recipe.shape("ONO","ESE","OTO");
        recipe.setIngredient('O',Material.OBSIDIAN);
        recipe.setIngredient('N',Material.NETHERITE_INGOT);
        recipe.setIngredient('E',Material.ECHO_SHARD);
        recipe.setIngredient('S',Material.NETHER_STAR);
        recipe.setIngredient('T',Material.TNT);
        if(!Bukkit.addRecipe(recipe))throw new IllegalStateException("Duplicate Stone Burner");
        Bukkit.getPluginManager().registerEvents(this,this);
        radar=new Radar(this);
        var quota=new SpiceQuota(this);
        getCommand("spicequota").setExecutor(quota);
        Bukkit.getScheduler().runTaskTimer(this,quota,20,20);
        for(Player p:Bukkit.getOnlinePlayers())enter(p);
        Bukkit.getScheduler().runTaskTimer(this,()->{
            radar.refresh();
            for(Player p:Bukkit.getOnlinePlayers())tick(p);
        },1,10);
    }
    @Override public void onDisable(){
        if(carryall!=null)carryall.close();
        if(radar!=null){Bukkit.removeRecipe(DEVICE);radar.close();}
    }
    private void enter(Player p){
        p.discoverRecipe(DEVICE);
        radar.join(p);
    }
    @EventHandler public void join(PlayerJoinEvent e){enter(e.getPlayer());}
    @EventHandler public void quit(PlayerQuitEvent e){radar.quit(e.getPlayer());}
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void death(PlayerDeathEvent e){e.getEntity().getPersistentDataContainer().remove(FLASH);}
    private static long remaining(Player p){
        return p.getPersistentDataContainer().getOrDefault(FLASH,PersistentDataType.LONG,0L)-System.currentTimeMillis();
    }
    private static void tick(Player p){
        if(!p.getPersistentDataContainer().has(FLASH))return;
        long ms=remaining(p);
        if(ms<=0){p.getPersistentDataContainer().remove(FLASH);return;}
        if(!p.isDead()&&!p.hasPotionEffect(PotionEffectType.BLINDNESS))
            p.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS,(int)Math.min(400,(ms+49)/50),0));
    }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void milk(EntityPotionEffectEvent e){
        if(e.getCause()==EntityPotionEffectEvent.Cause.MILK&&e.getEntity() instanceof Player p
            &&e.getModifiedType()==PotionEffectType.BLINDNESS&&remaining(p)>0)e.setCancelled(true);
    }
    @EventHandler(priority=EventPriority.HIGHEST)
    public void arm(PlayerInteractEvent e){
        Player p=e.getPlayer();
        if(e.getHand()!=EquipmentSlot.HAND || e.getAction()!=org.bukkit.event.block.Action.RIGHT_CLICK_AIR ||
            !p.isSneaking()||!arrakis(p)||!p.getWorld().getPVP()||p.getGameMode()!=GameMode.SURVIVAL)return;
        var item=p.getInventory().getItemInMainHand();
        if(item.getType()!=Material.ECHO_SHARD || !item.getItemMeta().getPersistentDataContainer().has(DEVICE)
            ||p.hasCooldown(Material.ECHO_SHARD))return;
        e.setCancelled(true);
        var center=p.getEyeLocation();
        item.subtract(1);
        p.setCooldown(Material.ECHO_SHARD,1200);
        for(Player other:center.getWorld().getPlayers())if(other.getLocation().distanceSquared(center)<=40*40)
            other.sendMessage(Component.text("STONE BURNER! Get behind cover within 5 seconds!"));
        center.getWorld().playSound(center,Sound.ENTITY_WITHER_SPAWN,1,1);
        Bukkit.getScheduler().runTaskLater(this,()->detonate(p,center),100);
    }
    private void detonate(Player owner,Location center){
        World world=center.getWorld();
        if(!owner.isOnline()||owner.isDead()||owner.getWorld()!=world||!world.getPVP()||
            !world.isChunkLoaded(center.getBlockX()>>4,center.getBlockZ()>>4))return;
        world.spawnParticle(Particle.EXPLOSION_EMITTER,center,1);
        world.playSound(center,Sound.ENTITY_GENERIC_EXPLODE,3,0.6f);
        for(Player target:world.getPlayers()){
            if(target.getGameMode()!=GameMode.SURVIVAL)continue;
            var delta=target.getEyeLocation().toVector().subtract(center.toVector());
            double distance=delta.length();
            if(distance>24||distance>0.01&&world.rayTraceBlocks(center,delta,distance,FluidCollisionMode.NEVER,true)!=null)continue;
            double before=target.getHealth()+target.getAbsorptionAmount();
            target.damage(distance<=8?8:2,owner);
            // Never apply blindness when PvP, spawn protection or a shield blocked the hit.
            if(target.isDead()||before<=target.getHealth()+target.getAbsorptionAmount())continue;
            target.getPersistentDataContainer().set(FLASH,PersistentDataType.LONG,System.currentTimeMillis()+20000L);
            tick(target);
        }
    }
}
