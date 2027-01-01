package com.example.dunerealms;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.bukkit.scheduler.BukkitTask;

/** Quarantines authenticated deposits until the saved claim journal has been reconciled. */
final class MachineDepositRecovery implements Listener, AutoCloseable {
    private static final int MAX_PENDING_READS = 2;
    private static final int PER_TICK = 32;

    private record ChunkId(UUID world, int x, int z) {
        static ChunkId at(Block block) {
            return new ChunkId(block.getWorld().getUID(), block.getX() >> 4, block.getZ() >> 4);
        }
    }

    private static final class State {
        private List<MachineLedger.ConfirmedClaim> claims;
        private int cursor;
        private boolean ready;
    }

    private final DuneCore core;
    private final MachineHarvest harvest;
    private final Map<ChunkId, State> loaded = new HashMap<>();
    private final ArrayDeque<ChunkId> queued = new ArrayDeque<>();
    private final ArrayDeque<ChunkId> reconcile = new ArrayDeque<>();
    private final BukkitTask ticker;
    private int readers;
    private boolean closed;

    MachineDepositRecovery(DuneCore core, MachineHarvest harvest) {
        this.core = core;
        this.harvest = harvest;
        Bukkit.getPluginManager().registerEvents(this, core);
        ticker = Bukkit.getScheduler().runTaskTimer(core, this::tick, 1, 1);
    }

    boolean ready(Block block) {
        if (!scope(block.getWorld())) return false;
        var id = ChunkId.at(block);
        var state = loaded.get(id);
        if (state == null && MachineProtection.loaded(block)) queue(id);
        return state != null && state.ready;
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        if (mustWait(event.getBlock())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onBrush(PlayerInteractEvent event) {
        if (event.getAction() == Action.RIGHT_CLICK_BLOCK && event.getItem() != null
            && event.getItem().getType() == Material.BRUSH && mustWait(event.getClickedBlock())) event.setCancelled(true);
    }

    /** Called if a native claim may have committed but its terrain change did not finish. */
    void recheck(Block block) {
        var id = ChunkId.at(block);
        loaded.remove(id);
        queued.remove(id);
        reconcile.remove(id);
        if (MachineProtection.loaded(block)) queue(id);
    }
    private boolean mustWait(Block block) {
        return block != null && scope(block.getWorld()) && harvest.authentic(block, block.getWorld().getName()) && !ready(block);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onChunkUnload(ChunkUnloadEvent event) {
        var chunk = event.getChunk();
        var id = new ChunkId(chunk.getWorld().getUID(), chunk.getX(), chunk.getZ());
        if (loaded.remove(id) != null) {
            queued.remove(id);
            reconcile.remove(id);
        }
    }

    private void queue(ChunkId id) {
        loaded.put(id, new State());
        queued.addLast(id);
    }

    private void tick() {
        while (readers < MAX_PENDING_READS && !queued.isEmpty()) {
            var id = queued.removeFirst();
            var state = loaded.get(id);
            if (state == null) continue;
            readers++;
            Bukkit.getScheduler().runTaskAsynchronously(core, () -> read(id, state));
        }
        int remaining = PER_TICK;
        while (remaining > 0 && !reconcile.isEmpty()) {
            var id = reconcile.peekFirst();
            var state = loaded.get(id);
            if (state == null) {
                reconcile.removeFirst();
                continue;
            }
            World world = Bukkit.getWorld(id.world());
            if (world == null || !world.isChunkLoaded(id.x(), id.z())) {
                loaded.remove(id);
                reconcile.removeFirst();
                continue;
            }
            while (remaining > 0 && state.cursor < state.claims.size()) {
                var claim = state.claims.get(state.cursor++);
                var pos = claim.position();
                if (pos.y() >= world.getMinHeight() && pos.y() < world.getMaxHeight()) {
                    var block = world.getBlockAt(pos.x(), pos.y(), pos.z());
                    if (harvest.authentic(block, claim.origin()) && claim.generation().equals(MachineDepositGeneration.read(block)))
                        block.setType(claim.origin().equals("arrakis") ? Material.SAND : Material.GRAVEL, false);
                }
                remaining--;
            }
            if (state.cursor == state.claims.size()) {
                state.ready = true;
                state.claims = List.of();
                reconcile.removeFirst();
            }
        }
    }

    private void read(ChunkId id, State expected) {
        List<MachineLedger.ConfirmedClaim> claims = null;
        try (var connection = core.sharedDatabase().connect()) {
            claims = MachineLedger.confirmedInChunk(connection, id.world(), id.x(), id.z());
        } catch (java.sql.SQLException failure) {
            core.getLogger().warning("Machine receipt read failed; affected chunk remains protected (" + failure.getSQLState() + ")");
        }
        var result = claims;
        if (!core.isEnabled()) return;
        Bukkit.getScheduler().runTask(core, () -> {
            readers--;
            if (closed || loaded.get(id) != expected) return;
            if (result == null) {
                loaded.remove(id);
                return;
            }
            expected.claims = result;
            reconcile.addLast(id);
        });
    }

    private static boolean scope(World world) {
        return world.getEnvironment() == World.Environment.NORMAL
            && (world.getName().equals("arrakis") || world.getName().equals("salusa_secundus"));
    }

    @Override public void close() {
        closed = true;
        ticker.cancel();
        HandlerList.unregisterAll(this);
        loaded.clear();
        queued.clear();
        reconcile.clear();
    }
}
