package com.dunerealms.jarvis;

import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.Consumable;
import java.util.*;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.*;
import org.bukkit.attribute.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.potion.*;

final class SpiceConsumption implements Listener {
    static final long WINDOW = 300_000L;
    static final long OVERDOSE = 30_000L;
    static final int CAP = 5;
    private static final NamespacedKey STATE = new NamespacedKey("dunerealms","melange_doses");
    private static final NamespacedKey HEARTS = new NamespacedKey("dunerealms","melange_hearts");
    private final Set<UUID> active = new HashSet<>();

    record Dose(int count, long until) {
        boolean overdose(){ return count > CAP; }
        boolean expired(long now){ return now >= until; }
        Dose eat(long now){
            if(expired(now)) return new Dose(1,now+WINDOW);
            if(overdose()) return this;
            return new Dose(count+1, now+(count==CAP ? OVERDOSE : WINDOW));
        }
        int extraHealth(){ return overdose() ? 0 : count*2; }
    }

    SpiceConsumption(Plugin plugin){
        Bukkit.getPluginManager().registerEvents(this,plugin);
        Bukkit.getOnlinePlayers().forEach(this::restore);
        Bukkit.getScheduler().runTaskTimer(plugin,()->{
            for(UUID id:List.copyOf(active)){
                Player player=Bukkit.getPlayer(id);
                if(player==null) active.remove(id);
                else if(!player.isDead()) restore(player);
            }
        },10,10);
    }

    static boolean makeEdible(ItemStack item){
        if(item==null||item.isEmpty()||!ExchangeInventory.rawSpice(item)||item.hasData(DataComponentTypes.CONSUMABLE))return false;
        // A consumable without a food component works at full hunger and gives no nutrition.
        item.setData(DataComponentTypes.CONSUMABLE,Consumable.consumable().consumeSeconds(1.6f));
        return true;
    }

    private Dose read(Player player){
        long[] data=player.getPersistentDataContainer().get(STATE,PersistentDataType.LONG_ARRAY);
        return data==null || data.length!=2 || data[0]<1 || data[0]>CAP+1
            ? new Dose(0,0) : new Dose((int)data[0],data[1]);
    }

    private void health(Player player,int points){
        var max=player.getAttribute(Attribute.MAX_HEALTH);
        if(max==null)return;
        var old=max.getModifier(HEARTS);
        if((old==null?0:old.getAmount())==points)return;
        if(old!=null)max.removeModifier(old);
        if(points>0)max.addTransientModifier(new AttributeModifier(HEARTS,points,AttributeModifier.Operation.ADD_NUMBER));
        if(!player.isDead() && player.getHealth()>max.getValue())player.setHealth(max.getValue());
    }

    private void clear(Player player){
        active.remove(player.getUniqueId());
        player.getPersistentDataContainer().remove(STATE);
        health(player,0);
    }

    private void restore(Player player){
        Dose dose=read(player);
        if(dose.expired(System.currentTimeMillis())){clear(player);return;}
        active.add(player.getUniqueId());
        health(player,dose.extraHealth());
        if(dose.overdose()){
            var existing=player.getPotionEffect(PotionEffectType.WITHER);
            if(existing==null)
                player.addPotionEffect(new PotionEffect(PotionEffectType.WITHER,(int)Math.max(1,(dose.until()-System.currentTimeMillis()+49)/50),0));
        }
    }

    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void eat(PlayerItemConsumeEvent event){
        if(!ExchangeInventory.rawSpice(event.getItem()))return;
        Player player=event.getPlayer();
        if(player.isDead())return;
        long now=System.currentTimeMillis();
        Dose old=read(player);
        if(old.overdose() && !old.expired(now))return;
        if(old.expired(now))health(player,0);
        Dose next=old.eat(now);
        player.getPersistentDataContainer().set(STATE,PersistentDataType.LONG_ARRAY,new long[]{next.count(),next.until()});
        restore(player);
        if(next.overdose()){
            player.sendMessage(Component.text("Spice overdose! Wither I for 30 seconds. Milk cannot cure it.",NamedTextColor.DARK_RED));
            return;
        }
        var max=player.getAttribute(Attribute.MAX_HEALTH);
        if(max!=null)player.setHealth(Math.min(max.getValue(),player.getHealth()+2));
        String message="Melange: +"+next.count()+"/5 hearts for 5 minutes.";
        player.sendActionBar(Component.text(message,NamedTextColor.GOLD));
        if(next.count()==CAP)player.sendMessage(Component.text(
            "Spice limit reached! Another dose within 5 minutes causes 30 seconds of Wither I.",NamedTextColor.RED));
    }

    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void milk(org.bukkit.event.entity.EntityPotionEffectEvent event){
        if(event.getCause()!=org.bukkit.event.entity.EntityPotionEffectEvent.Cause.MILK ||
           !(event.getEntity() instanceof Player p)||event.getModifiedType()!=PotionEffectType.WITHER)return;
        var dose=read(p);
        if(dose.overdose()&&!dose.expired(System.currentTimeMillis()))event.setCancelled(true);
    }

    @EventHandler public void join(PlayerJoinEvent e){restore(e.getPlayer());}
    @EventHandler public void quit(PlayerQuitEvent e){active.remove(e.getPlayer().getUniqueId());}
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void death(PlayerDeathEvent e){clear(e.getEntity());}
}
