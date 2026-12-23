package com.example.dunerealms;

import java.util.List;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.world.StructureGrowEvent;

/** Native edits revoke machine ownership so a subsequent yard teardown cannot overwrite them. */
final class MachineYardOwnership implements Listener {
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void protectHome(BlockBreakEvent event) {
        if (!(event instanceof MachineYardApply.Removal) && MachineHome.identify(event.getBlock()) != null) {
            event.setCancelled(true);
            event.getPlayer().sendMessage("Withdraw all contents and retire the machine through /dune machine.");
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void protectHome(BlockBurnEvent event) {
        if (MachineHome.identify(event.getBlock()) != null) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void protectHome(BlockExplodeEvent event) {
        event.blockList().removeIf(block -> MachineHome.identify(block) != null);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void protectHome(EntityExplodeEvent event) {
        event.blockList().removeIf(block -> MachineHome.identify(block) != null);
    }
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void breakBlock(BlockBreakEvent event) {
        if (!(event instanceof MachineYardApply.Removal)) external(event.getBlock());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void place(BlockPlaceEvent event) {
        if (!(event instanceof MachineYardApply.Placement)) external(event.getBlock());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void burn(BlockBurnEvent event) { external(event.getBlock()); }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void explodeBlock(BlockExplodeEvent event) { event.blockList().forEach(this::external); }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void explodeEntity(EntityExplodeEvent event) { event.blockList().forEach(this::external); }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void entityChange(EntityChangeBlockEvent event) { external(event.getBlock()); }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void grow(StructureGrowEvent event) { event.getBlocks().forEach(state -> external(state.getBlock())); }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void extend(BlockPistonExtendEvent event) { move(event.getBlocks(), event.getDirection()); }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void retract(BlockPistonRetractEvent event) { move(event.getBlocks(), event.getDirection().getOppositeFace()); }

    private void move(List<Block> blocks, BlockFace direction) {
        for (var block : blocks) {
            external(block);
            external(block.getRelative(direction));
        }
    }

    private void external(Block block) {
        World world = block.getWorld();
        if (world.getEnvironment() == World.Environment.NORMAL
            && (world.getName().equals("arrakis") || world.getName().equals("salusa_secundus"))) MachineYardApply.disown(block);
    }
}
