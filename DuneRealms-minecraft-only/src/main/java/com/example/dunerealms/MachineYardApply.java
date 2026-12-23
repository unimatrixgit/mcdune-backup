package com.example.dunerealms;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Barrel;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.TileState;
import org.bukkit.entity.Player;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockCanBuildEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

/** One authenticated, reversible native edit at a time; the controller owns the per-tick budget. */
final class MachineYardApply {
    enum Result { DONE, DENIED, RETRY, EDITED }

    private final MachineProtection protection;

    MachineYardApply(MachineProtection protection) {
        this.protection = protection;
    }

    Result place(Player actor, MachineYard.Cell cell, MachineHome.Binding binding, ItemStack crate) {
        Block block = cell.block(actor.getWorld());
        if (block == null) return Result.RETRY;
        String oldOwner = marker(block);
        if (oldOwner != null) {
            if (!oldOwner.equals(binding.machine().toString()) || !block.getBlockData().equals(cell.placed())) return Result.EDITED;
            return block.getType() != Material.BARREL || binding.equals(MachineHome.identify(block)) ? Result.DONE : Result.EDITED;
        }
        var original = cell.beforePlacement(actor.getWorld()).orElse(null);
        if (original == null) return Result.EDITED;
        if (!binding.owner().equals(actor.getUniqueId()) || !protection.allowed(actor, block, MachineProtection.Edit.PLACE))
            return Result.DENIED;
        var canBuild = new BlockCanBuildEvent(block, actor, cell.placed(), true, EquipmentSlot.HAND);
        Bukkit.getPluginManager().callEvent(canBuild);
        if (!canBuild.isBuildable() || !block.getBlockData().equals(cell.original())) return Result.DENIED;

        block.setBlockData(cell.placed(), false);
        var event = new Placement(block, original, block.getRelative(BlockFace.DOWN), crate, actor);
        Bukkit.getPluginManager().callEvent(event);
        if (!block.getBlockData().equals(cell.placed())) return Result.EDITED;
        if (event.isCancelled() || !event.canBuild()
            || block.getType() == Material.BARREL && !MachineHome.bindFreshBarrel(block, binding)) {
            if (block.getState() instanceof Barrel barrel && !barrel.getSnapshotInventory().isEmpty()) return Result.EDITED;
            block.setBlockData(cell.original(), false);
            return Result.DENIED;
        }
        block.getChunk().getPersistentDataContainer().set(key(block), PersistentDataType.STRING, binding.machine().toString());
        return Result.DONE;
    }

    Result restoreMissingHome(Player actor, MachineYard.Cell cell, MachineHome.Binding binding, ItemStack crate) {
        var block = cell.block(actor.getWorld());
        if (block == null) return Result.RETRY;
        String oldOwner = marker(block);
        if (!block.getType().isAir() || !cell.original().getMaterial().isAir() || cell.placed().getMaterial() != Material.BARREL
            || oldOwner != null && !oldOwner.equals(binding.machine().toString())) return Result.EDITED;
        if (!protection.allowed(actor, block, MachineProtection.Edit.PLACE)) return Result.DENIED;
        if (oldOwner != null) disown(block);
        return place(actor, cell, binding, crate);
    }
    Result restore(Player actor, MachineYard.Cell cell, MachineHome.Binding binding) {
        Block block = cell.block(actor.getWorld());
        if (block == null) return Result.RETRY;
        String current = marker(block);
        if (!binding.machine().toString().equals(current)) return Result.EDITED;
        if (!block.getBlockData().equals(cell.placed())) return Result.EDITED;
        if (block.getState() instanceof TileState tile && (!(tile instanceof Barrel barrel)
            || !binding.equals(MachineHome.identify(block)) || !barrel.getSnapshotInventory().isEmpty())) return Result.EDITED;
        if (!binding.owner().equals(actor.getUniqueId()) || !protection.allowed(actor, block, MachineProtection.Edit.BREAK)
            || !cell.original().getMaterial().isAir() && !protection.allowed(actor, block, MachineProtection.Edit.PLACE))
            return Result.DENIED;
        var event = new Removal(block, actor);
        Bukkit.getPluginManager().callEvent(event);
        if (event.isCancelled()) return Result.DENIED;
        if (!block.getBlockData().equals(cell.placed()) || !binding.machine().toString().equals(marker(block))) return Result.EDITED;
        if (block.getState() instanceof Barrel barrel && !barrel.getSnapshotInventory().isEmpty()) return Result.EDITED;
        block.setBlockData(cell.original(), false);
        disown(block);
        return Result.DONE;
    }

    static void disown(Block block) {
        if (MachineProtection.loaded(block)) block.getChunk().getPersistentDataContainer().remove(key(block));
    }

    private static String marker(Block block) {
        return block.getChunk().getPersistentDataContainer().get(key(block), PersistentDataType.STRING);
    }

    private static NamespacedKey key(Block block) {
        return new NamespacedKey("dunerealms", "machine_yard_" + (block.getX() & 15) + "_" + block.getY() + "_" + (block.getZ() & 15));
    }

    static final class Placement extends BlockPlaceEvent {
        Placement(Block block, org.bukkit.block.BlockState before, Block against, ItemStack crate, Player actor) {
            super(block, before, against, crate, actor, true, EquipmentSlot.HAND);
        }
    }

    static final class Removal extends BlockBreakEvent {
        Removal(Block block, Player actor) {
            super(block, actor);
            setExpToDrop(0);
            setDropItems(false);
        }
    }
}
