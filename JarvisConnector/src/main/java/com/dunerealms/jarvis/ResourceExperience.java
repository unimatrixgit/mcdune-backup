package com.dunerealms.jarvis;

import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.event.*;
import org.bukkit.event.block.*;
import org.bukkit.event.entity.EntityBreedEvent;
import org.bukkit.persistence.PersistentDataType;

final class ResourceExperience implements Listener {
    static int reward(Material type, int xp, int coalRoll) {
        if (type == Material.ANCIENT_DEBRIS) return 18 * coalRoll;
        if (type != TinOre.CARRIER && !type.name().endsWith("_ORE")) return xp;
        return xp > 0 ? 3 * xp : 3 * coalRoll;
    }

    static int breeding(int xp) {
        return (int)Math.min(Integer.MAX_VALUE, 4L * Math.max(0, xp));
    }

    @EventHandler(priority=EventPriority.HIGH, ignoreCancelled=true)
    public void breed(EntityBreedEvent event) {
        event.setExperience(breeding(event.getExperience()));
    }

    @EventHandler(priority=EventPriority.HIGHEST, ignoreCancelled=true)
    public void mine(BlockBreakEvent event) {
        var b = event.getBlock();
        var type = b.getType();
        if (type == TinOre.CARRIER && !TinOre.ore(b)) return;
        if (type != Material.ANCIENT_DEBRIS && type != TinOre.CARRIER && !type.name().endsWith("_ORE")) return;
        var player = event.getPlayer();
        if (player.getGameMode() != GameMode.SURVIVAL && player.getGameMode() != GameMode.ADVENTURE) return;
        var tool = player.getInventory().getItemInMainHand();
        if (!b.isPreferredTool(tool) || tool.containsEnchantment(Enchantment.SILK_TOUCH)) return;
        if (!event.isDropItems() && type != TinOre.CARRIER) return;
        if (type == Material.ANCIENT_DEBRIS && placed(b)) return;
        event.setExpToDrop(reward(type, event.getExpToDrop(), ThreadLocalRandom.current().nextInt(1,3)));
    }

    // Debris drops itself. Keep placement markers through restarts and piston moves.
    private static NamespacedKey key(Block b) {
        return new NamespacedKey("dunerealms","placed_debris_"+(b.getX()&15)+"_"+b.getY()+"_"+(b.getZ()&15));
    }
    private static boolean placed(Block b) {
        return b.getChunk().getPersistentDataContainer().has(key(b),PersistentDataType.BYTE);
    }
    private static void mark(Block b) {
        b.getChunk().getPersistentDataContainer().set(key(b),PersistentDataType.BYTE,(byte)1);
    }
    private static void clear(Block b) {
        b.getChunk().getPersistentDataContainer().remove(key(b));
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void place(BlockPlaceEvent e) {
        if (e.getBlock().getType()==Material.ANCIENT_DEBRIS) mark(e.getBlock());
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void broken(BlockBreakEvent e) {
        if (e.isDropItems() && e.getBlock().getType()==Material.ANCIENT_DEBRIS) clear(e.getBlock());
    }
    private void move(java.util.List<Block> blocks, BlockFace direction) {
        var moved=blocks.stream().filter(b->b.getType()==Material.ANCIENT_DEBRIS && placed(b)).toList();
        moved.forEach(ResourceExperience::clear);
        moved.forEach(b->mark(b.getRelative(direction)));
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void extend(BlockPistonExtendEvent e){move(e.getBlocks(),e.getDirection());}
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void retract(BlockPistonRetractEvent e){move(e.getBlocks(),e.getDirection());}
}
