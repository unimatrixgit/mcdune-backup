package com.example.dunerealms;

import java.util.Map;
import java.util.WeakHashMap;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.command.ConsoleCommandSender;
import io.papermc.paper.command.brigadier.BasicCommand;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import org.bukkit.NamespacedKey;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityTeleportEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

final class SalusaWorms implements BasicCommand, Listener, AutoCloseable {
    private static final Map<DuneCore, SalusaWorms> ACTIVE = new WeakHashMap<>();
    private static final NamespacedKey WORM = new NamespacedKey("dunerealms", "salusa_sandworm");
    private static final NamespacedKey ITEM = new NamespacedKey("dunerealms", "item");
    private static final NamespacedKey ORIGIN = new NamespacedKey("dunerealms", "origin_world");
    private static final NamespacedKey PROVENANCE = new NamespacedKey("dunerealms", "salusa_light_spice");

    private final SandwormMobs worms;
    private final WormEcology ecology;
    private final Thumper thumper;

    private SalusaWorms(DuneCore plugin) {
        worms = new SandwormMobs(plugin, WORM, WormWorldProfile.SALUSA);
        ecology = new WormEcology(plugin, worms);
        thumper = new Thumper(plugin, worms);
        Bukkit.getPluginManager().registerEvents(this, plugin);
        plugin.getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS, event ->
            event.registrar().register("salusacycle", "Start or check Salusa's Light Spice cycle", this));
        plugin.getLogger().info("Salusa sandworm lifecycle ready (Light Spice)");
    }

    static void startIfKaitain(DuneCore plugin) {
        if (Bukkit.getWorld("kaitain") == null || !plugin.getConfig().getBoolean("salusa.worms-enabled", true)) return;
        ACTIVE.computeIfAbsent(plugin, SalusaWorms::new);
    }

    static void stop(DuneCore plugin) {
        var current = ACTIVE.remove(plugin);
        if (current != null) current.close();
    }

    static boolean machineDeposit(DuneCore plugin, org.bukkit.block.Block block) {
        var controller = ACTIVE.get(plugin);
        return controller != null && block.getType() == Material.SUSPICIOUS_GRAVEL
            && controller.ecology.isMakersSpice(block);
    }

    static ItemStack lightSpice(int amount) {
        ItemStack item = new ItemStack(Material.YELLOW_DYE, amount);
        item.editMeta(meta -> {
            meta.displayName(Component.text("Light Spice", NamedTextColor.YELLOW));
            meta.lore(java.util.List.of(Component.text("A pale spice from the wastes of Salusa Secundus.", NamedTextColor.GRAY)));
            var tags = meta.getPersistentDataContainer();
            tags.set(ITEM, PersistentDataType.STRING, "light_spice");
            tags.set(ORIGIN, PersistentDataType.STRING, WormWorldProfile.SALUSA.worldName);
            tags.set(PROVENANCE, PersistentDataType.BYTE, (byte) 1);
        });
        return item;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void death(EntityDeathEvent event) {
        if (!worms.isWorm(event.getEntity())) return;
        ecology.lightBloom(event.getEntity().getLocation(), true, WormLifeCycle.spiceFactor(worms.sizeOf(event.getEntity())));
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void noWormTransfer(EntityTeleportEvent event) {
        if (event.getTo() != null && worms.isWorm(event.getEntity())
            && !WormWorldProfile.SALUSA.contains(event.getTo().getWorld())) event.setCancelled(true);
    }

    @Override public boolean canUse(CommandSender sender) { return sender instanceof ConsoleCommandSender; }
    @Override public void execute(CommandSourceStack source, String[] arguments) {
        CommandSender sender = source.getSender();
        if (!(sender instanceof ConsoleCommandSender)) {
            sender.sendMessage("This command is available from the server console only.");
            return;
        }
        World world = WormWorldProfile.SALUSA.world();
        if (world == null) {
            sender.sendMessage("Salusa Secundus is not loaded.");
            return;
        }
        if (arguments.length == 1 && arguments[0].equals("status")) {
            sender.sendMessage("Salusa Light Spice cycle: " + ecology.bootstrapStatus(world) + "; adult worms=" + worms.count());
            return;
        }
        if ((arguments.length != 1 && arguments.length != 3) || !arguments[0].equals("start")) {
            sender.sendMessage("Usage: salusacycle status | salusacycle start [x z]");
            return;
        }
        if (!ecology.bootstrapStatus(world).equals("not started")) {
            sender.sendMessage("Salusa Light Spice cycle: " + ecology.bootstrapStatus(world));
            return;
        }
        Location selected = arguments.length == 3 ? requestedSite(world, arguments[1], arguments[2]) : nearSpawn(world);
        if (selected == null) {
            sender.sendMessage("No safe sand footprint in loaded chunks. Choose loaded, unclaimed sand and supply x z.");
        } else if (ecology.bootstrap(selected)) {
            sender.sendMessage("Salusa Light Spice cycle queued at " + selected.getBlockX() + ", " + selected.getBlockZ() + ". Check salusacycle status.");
        } else sender.sendMessage("Salusa ecology is disabled or another bloom is currently running.");
    }

    private static Location requestedSite(World world, String rawX, String rawZ) {
        try {
            int x = Integer.parseInt(rawX), z = Integer.parseInt(rawZ);
            if (Math.abs((long)x) > 30_000_000 || Math.abs((long)z) > 30_000_000) return null;
            return safeSite(world, x, z);
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    private static Location nearSpawn(World world) {
        Location spawn = world.getSpawnLocation();
        for (int radius = 0; radius <= 32; radius += 8) {
            for (int dx = -radius; dx <= radius; dx += 8) for (int dz = -radius; dz <= radius; dz += 8) {
                if (Math.max(Math.abs(dx), Math.abs(dz)) != radius) continue;
                Location candidate = safeSite(world, spawn.getBlockX() + dx, spawn.getBlockZ() + dz);
                if (candidate != null) return candidate;
            }
        }
        return null;
    }

    private static Location safeSite(World world, int x, int z) {
        int pad = 6;
        if (!world.isChunkLoaded((x-pad)>>4,(z-pad)>>4) || !world.isChunkLoaded((x-pad)>>4,(z+pad)>>4)
            || !world.isChunkLoaded((x+pad)>>4,(z-pad)>>4) || !world.isChunkLoaded((x+pad)>>4,(z+pad)>>4)) return null;
        var center = world.getHighestBlockAt(x, z);
        Location at = center.getLocation().add(.5, 1, .5);
        if (!sand(center.getType()) || !world.getWorldBorder().isInside(at)
            || !WormHabitat.unclaimed(world, x-pad, z-pad, x+pad, z+pad)) return null;
        for (int dx : new int[]{-4,4}) for (int dz : new int[]{-4,4}) {
            if (!sand(world.getHighestBlockAt(x+dx, z+dz).getType())) return null;
        }
        return at;
    }

    private static boolean sand(Material kind) {
        return kind == Material.SAND || kind == Material.RED_SAND;
    }

    @Override public void close() {
        HandlerList.unregisterAll(this);
        thumper.close();
        ecology.close();
        worms.close();
    }
}
