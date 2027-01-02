package com.example.duneterrain;

import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitRunnable;

final class DesertLions implements Listener {
    private static final NamespacedKey LION = new NamespacedKey("dunerealms","desert_lion");
    private final Plugin plugin;

    DesertLions(Plugin plugin) { this.plugin = plugin; }

    void start() {
        Bukkit.getPluginManager().registerEvents(this,plugin);
        plugin.getLogger().info("Desert Lion ecology ready on Arrakis");
        Bukkit.getScheduler().runTaskTimer(plugin,this::hunt,40,20);
        Bukkit.getScheduler().runTaskTimer(plugin,this::roam,1200,1200);
    }

    private static boolean lion(Cat cat) {
        return cat.getPersistentDataContainer().has(LION,PersistentDataType.BYTE);
    }

    static boolean food(String id) { return "jerboa_raw_meat".equals(id); }
    static boolean habitat(String world,Material floor,int light) {
        return "arrakis".equalsIgnoreCase(world) && (floor==Material.SAND || floor==Material.RED_SAND) && light==15;
    }

    private void roam() {
        World w=Bukkit.getWorld("arrakis");
        if(w==null || !Boolean.TRUE.equals(w.getGameRuleValue(GameRule.DO_MOB_SPAWNING))) return;
        var rng=ThreadLocalRandom.current();
        for(Player player:w.getPlayers()) {
            if(player.getGameMode()==GameMode.SPECTATOR || rng.nextDouble()>=0.15) continue;
            var at=player.getLocation();
            double angle=rng.nextDouble(Math.PI*2);
            int x=at.getBlockX()+(int)(32*Math.cos(angle)),z=at.getBlockZ()+(int)(32*Math.sin(angle));
            if(!w.isChunkLoaded(x>>4,z>>4)) continue;
            var ground=w.getHighestBlockAt(x,z,HeightMap.MOTION_BLOCKING_NO_LEAVES);
            Location pos=ground.getLocation().add(.5,1,.5);
            if(!w.getWorldBorder().isInside(pos) || !habitat(w.getName(),ground.getType(),pos.getBlock().getLightFromSky())
                || Math.abs(at.getY()-pos.getY())>12 || !pos.getBlock().isEmpty() || !ground.getRelative(0,2,0).isEmpty()) continue;
            if(w.getNearbyEntities(pos,64,32,64,e->e instanceof Cat c && lion(c) && !c.isTamed()).isEmpty()
               && w.getEntitiesByClass(Cat.class).stream().filter(c->lion(c)&&!c.isTamed()).limit(12).count()<12) {
                w.spawn(pos,Cat.class,cat->{
                    cat.getPersistentDataContainer().set(LION,PersistentDataType.BYTE,(byte)1);
                    cat.setAdult();
                    cat.setAgeLock(true);
                    cat.setCatType(Cat.Type.RED);
                    cat.getAttribute(Attribute.SCALE).setBaseValue(1.85);
                    cat.getAttribute(Attribute.MAX_HEALTH).setBaseValue(30);
                    cat.setHealth(30);
                    cat.setCustomName("Desert Lion");
                    cat.setCustomNameVisible(true);
                    cat.setRemoveWhenFarAway(true);
                    cat.setPersistent(false);
                });
                break;
            }
        }
    }

    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void interact(PlayerInteractEntityEvent event) {
        if(!(event.getRightClicked() instanceof Cat cat) || !lion(cat)) return;
        if(event instanceof org.bukkit.event.player.PlayerInteractAtEntityEvent) return;
        Player player=event.getPlayer();
        ItemStack stack=player.getInventory().getItem(event.getHand());
        if(stack.getType()==Material.NAME_TAG && cat.isTamed() && !player.getUniqueId().equals(cat.getOwnerUniqueId())) {
            event.setCancelled(true);
            return;
        }
        if(stack.getType()==Material.COD || stack.getType()==Material.SALMON) { event.setCancelled(true); return; }
        if(!food(ArrakisEcology.itemId(stack))) return;
        event.setCancelled(true);
        if(cat.isTamed()) {
            if(!player.getUniqueId().equals(cat.getOwnerUniqueId())) return;
            double max=cat.getAttribute(Attribute.MAX_HEALTH).getValue();
            if(cat.getHealth()>=max) return;
            cat.setHealth(Math.min(max,cat.getHealth()+8));
        } else {
            var tame=new EntityTameEvent(cat,player);
            Bukkit.getPluginManager().callEvent(tame);
            if(tame.isCancelled() || !cat.isValid()) return;
            if(ThreadLocalRandom.current().nextInt(3)!=0) {
                ArrakisEcology.consume(player,event.getHand());
                cat.getWorld().spawnParticle(Particle.SMOKE,cat.getEyeLocation(),6,.2,.2,.2);
                return;
            }
            cat.setOwner(player);
            cat.setPersistent(true);
            cat.setRemoveWhenFarAway(false);
            cat.setCollarColor(DyeColor.LIGHT_BLUE);
            cat.setSitting(false);
            player.sendMessage("Desert Lion tamed! Use an empty hand to sit or follow, dye to recolour the collar and Raw Jerboa Meat to heal.");
        }
        ArrakisEcology.consume(player,event.getHand());
        cat.getWorld().spawnParticle(Particle.HEART,cat.getEyeLocation(),7,.3,.3,.3);
    }

    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void drop(EntityDeathEvent event) {
        if(!(event.getEntity() instanceof Cat cat) || !lion(cat) || !"arrakis".equalsIgnoreCase(cat.getWorld().getName())) return;
        event.getDrops().clear();
        if(!cat.isAdult()) return;
        var jarvis=Bukkit.getPluginManager().getPlugin("JarvisTranslator");
        if(jarvis==null || !jarvis.isEnabled()) return;
        try {
            var meat=(ItemStack)jarvis.getClass().getMethod("regionalItem",String.class,World.class)
                .invoke(jarvis,"raw_lion_meat",cat.getWorld());
            if(meat!=null) event.getDrops().add(meat);
            else plugin.getLogger().warning("Raw Lion Meat is missing from regional cooking");
        } catch(ReflectiveOperationException error) {
            plugin.getLogger().warning("Lion meat unavailable: "+error);
        }
    }

    static boolean quarry(String name,String player,String owner) {
        return name!=null && name.equalsIgnoreCase(player) && !player.equalsIgnoreCase(owner);
    }

    private void hunt() {
        var world=Bukkit.getWorld("arrakis");
        if(world==null || !world.getPVP() || world.getPlayers().size()<2) return;
        for(var cat:world.getEntitiesByClass(Cat.class)) {
            if(!lion(cat)||!cat.isTamed()||!cat.isAdult()||cat.isSitting()||guarding.contains(cat.getUniqueId())
                || !(cat.getOwner() instanceof Player owner) || owner.getWorld()!=world || owner.isDead()
                || owner.getGameMode()==GameMode.SPECTATOR || !owner.isOnline()) continue;
            String name=cat.getCustomName();
            if(name==null || name.equals("Desert Lion")) continue;
            var target=Bukkit.getPlayerExact(name);
            if(target==null || !quarry(name,target.getName(),owner.getName()) || target.getWorld()!=world
                || !owner.canSee(target) || target.isDead() || target.isInvulnerable()
                || target.getGameMode()==GameMode.CREATIVE || target.getGameMode()==GameMode.SPECTATOR
                || target.hasMetadata("NPC") || target.getLocation().distanceSquared(cat.getLocation())>64*64) continue;
            var team=Bukkit.getScoreboardManager().getMainScoreboard().getEntryTeam(owner.getName());
            if(team!=null && !team.allowFriendlyFire() && team.hasEntry(target.getName())) continue;
            if(cat.getLocation().distanceSquared(target.getLocation())<=5 && cat.hasLineOfSight(target)) {
                cat.swingMainHand();
                target.damage(4,owner);
            } else cat.getPathfinder().moveTo(target,1.35);
        }
    }

    private final java.util.Set<java.util.UUID> guarding=new java.util.HashSet<>();

    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void defend(EntityDamageByEntityEvent event) {
        if(!(event.getEntity() instanceof Player owner) || !owner.getWorld().getName().equalsIgnoreCase("arrakis")) return;
        Object attacker=event.getDamager() instanceof Projectile shot ? shot.getShooter() : event.getDamager();
        if(!(attacker instanceof Monster target) || target.hasMetadata("NPC") || event.getFinalDamage()<=0) return;
        for(Entity e:owner.getNearbyEntities(14,8,14)) {
            if(!(e instanceof Cat cat) || !lion(cat) || cat.isSitting() || !owner.getUniqueId().equals(cat.getOwnerUniqueId())
                || !guarding.add(cat.getUniqueId())) continue;
            new BukkitRunnable() {
                int ticks;
                public void run() {
                    if(++ticks>12 || !owner.isOnline() || owner.isDead() || !cat.isValid() || cat.isSitting() || !target.isValid()
                        || !owner.getUniqueId().equals(cat.getOwnerUniqueId()) || cat.getWorld()!=target.getWorld()
                        || owner.getWorld()!=cat.getWorld() || owner.getLocation().distanceSquared(target.getLocation())>256
                        || cat.getLocation().distanceSquared(owner.getLocation())>324) {
                        guarding.remove(cat.getUniqueId());
                        cancel();
                        return;
                    }
                    if(cat.getLocation().distanceSquared(target.getLocation())<=5 && cat.hasLineOfSight(target)) {
                        cat.swingMainHand();
                        target.damage(5,cat);
                    } else cat.getPathfinder().moveTo(target,1.3);
                }
            }.runTaskTimer(plugin,1,10);
        }
    }
}
