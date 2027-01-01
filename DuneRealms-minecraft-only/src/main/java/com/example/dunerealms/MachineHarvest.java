package com.example.dunerealms;

import java.lang.reflect.Method;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BrushableBlock;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Player;
import org.bukkit.event.block.BlockBreakEvent;

/** Reads authoritative native deposit identity and checks the real owner's mutation permission. */
final class MachineHarvest {
    record Deposit(Block block, BlockData expected, String origin, String generation) {
        MachineLedger.Position position() {
            return new MachineLedger.Position(block.getWorld().getUID(), block.getX(), block.getY(), block.getZ());
        }
    }

    private final MachineProtection protection;
    private final DuneCore core;

    MachineHarvest(DuneCore core, MachineProtection protection) {
        this.core = core;
        this.protection = protection;
    }

    Deposit candidate(Player owner, MachineRules.Type type, Block block) {
        String world = block.getWorld().getName();
        if (!MachineRules.allowedIn(type, world, "arrakis", "salusa_secundus")
            || !protection.allowed(owner, block, MachineProtection.Edit.BREAK)) return null;
        if (!emptyBrushable(block)) return null;
        Material material = block.getType();
        if (world.equals("arrakis")) {
            if (material != Material.SUSPICIOUS_SAND || !arrakisDeposit(block)) return null;
        } else if (material != Material.SUSPICIOUS_GRAVEL || !salusaDeposit(block)) return null;
        String generation = MachineDepositGeneration.read(block);
        return generation == null ? null : new Deposit(block, block.getBlockData().clone(), world, generation);
    }

    boolean confirm(Player owner, Deposit deposit) {
        Block block = deposit.block();
        if (!protection.allowed(owner, block, MachineProtection.Edit.BREAK)
            || !block.getBlockData().equals(deposit.expected())) return false;
        AutomationBreakEvent event = new AutomationBreakEvent(block, owner);
        Bukkit.getPluginManager().callEvent(event);
        return !event.isCancelled() && block.getBlockData().equals(deposit.expected()) && deposit.generation().equals(MachineDepositGeneration.read(block))
            && authentic(block, deposit.origin());
    }

    boolean authentic(Block block, String origin) {
        if (!MachineProtection.loaded(block) || block.getWorld().getEnvironment() != org.bukkit.World.Environment.NORMAL
            || !block.getWorld().getName().equals(origin)) return false;
        return switch (origin) {
            case "arrakis" -> block.getType() == Material.SUSPICIOUS_SAND && emptyBrushable(block) && arrakisDeposit(block);
            case "salusa_secundus" -> block.getType() == Material.SUSPICIOUS_GRAVEL && emptyBrushable(block) && salusaDeposit(block);
            default -> false;
        };
    }
    private static boolean emptyBrushable(Block block) {
        return block.getState() instanceof BrushableBlock state && state.getLootTable() == null
            && (state.getItem() == null || state.getItem().isEmpty());
    }

    private boolean arrakisDeposit(Block block) {
        if (core.isArrakisMachineBloom(block)) return true;
        if (MachineDepositGeneration.matchesCorePosition(block)) return true;
        var terrain = Bukkit.getPluginManager().getPlugin("DuneTerrain");
        if (terrain == null || !terrain.isEnabled()) return false;
        try {
            Method provenance = terrain.getClass().getMethod("isGeneratedSpiceDeposit", Block.class);
            return Boolean.TRUE.equals(provenance.invoke(terrain, block));
        } catch (ReflectiveOperationException | LinkageError unavailable) {
            return false;
        }
    }

    private boolean salusaDeposit(Block block) {
        try {
            // The retained Kaitain jar intentionally namespaced the v2 controller so it cannot replace the old Core worm manager.
            Class<?> controller = core.getClass().getClassLoader().loadClass("com.example.dunerealms.SalusaV2SalusaWorms");
            Method provenance = controller.getDeclaredMethod("machineDeposit", DuneCore.class, Block.class);
            return Boolean.TRUE.equals(provenance.invoke(null, core, block));
        } catch (ReflectiveOperationException | LinkageError unavailable) {
            return false;
        }
    }

    /** Other protection listeners see a normal BlockBreakEvent; Core's player-only spice paths ignore this marker. */
    static final class AutomationBreakEvent extends BlockBreakEvent {
        AutomationBreakEvent(Block block, Player player) {
            super(block, player);
            setDropItems(false);
            setExpToDrop(0);
        }
    }
}
