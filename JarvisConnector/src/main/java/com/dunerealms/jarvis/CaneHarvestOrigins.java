package com.dunerealms.jarvis;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.ItemSpawnEvent;
import org.bukkit.plugin.Plugin;

/** Track only unstamped upper-cane drops from a confirmed native player harvest. */
final class CaneHarvestOrigins implements Listener {
    private static final int MAX_COLUMN=32, MAX_PENDING=1024;
    private static final NamespacedKey PREVIEW=new NamespacedKey("dunerealms","preview_only");
    private static final NamespacedKey LEGACY=new NamespacedKey("dunerealms","item");
    private record Pos(UUID world,int x,int y,int z) {}
    private record Harvest(BlockBreakEvent event,Block base) {}

    private final Map<Pos,Harvest> pending=new HashMap<>();
    private final Plugin plugin;

    static void start(Plugin plugin){
        Bukkit.getPluginManager().registerEvents(new CaneHarvestOrigins(plugin),plugin);
    }

    private CaneHarvestOrigins(Plugin plugin){this.plugin=plugin;}

    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void broken(BlockBreakEvent event){
        var base=event.getBlock();
        var mode=event.getPlayer().getGameMode();
        if(base.getType()!=Material.SUGAR_CANE||!event.isDropItems()
            ||mode!=GameMode.SURVIVAL&&mode!=GameMode.ADVENTURE)return;
        if(ItemOrigin.label(base.getWorld().getName())==null||pending.size()>=MAX_PENDING)return;

        var harvest=new Harvest(event,base);
        for(int i=1;i<=MAX_COLUMN&&base.getY()+i<base.getWorld().getMaxHeight()&&pending.size()<MAX_PENDING;i++){
            var upper=base.getRelative(BlockFace.UP,i);
            if(upper.getType()!=Material.SUGAR_CANE)break;
            pending.put(position(upper),harvest);
        }
        Bukkit.getScheduler().runTaskLater(plugin,()->pending.values().removeIf(value->value==harvest),3);
    }

    @EventHandler(priority=EventPriority.HIGH,ignoreCancelled=true)
    public void spawned(ItemSpawnEvent event){
        var entity=event.getEntity();
        var drop=entity.getItemStack();
        if(drop.getType()!=Material.SUGAR_CANE||drop.getAmount()!=1||entity.getThrower()!=null)return;
        var at=event.getLocation().getBlock();
        var position=position(at);
        var harvest=pending.get(position);
        if(harvest==null||harvest.event().isCancelled()||!harvest.event().isDropItems()
            ||harvest.base().getType()==Material.SUGAR_CANE)return;
        var data=drop.getItemMeta().getPersistentDataContainer();
        if(data.has(ItemOrigin.WORLD)||data.has(PREVIEW)||data.has(LEGACY)||data.has(RegionalFoodItem.ENGINE_ID))return;
        ItemOrigin.created(drop,at.getWorld().getName());
        entity.setItemStack(drop);
        pending.remove(position);
    }

    private static Pos position(Block block){
        return new Pos(block.getWorld().getUID(),block.getX(),block.getY(),block.getZ());
    }
}
