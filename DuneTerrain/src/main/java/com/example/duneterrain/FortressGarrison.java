package com.example.duneterrain;

import java.util.*;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.Chest;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;

/**
 * Pillager-outpost mechanic for the Harkonnen fortress: while a player is near a loaded outpost, Harkonnen pillagers
 * (and one commander) are kept up to strength, and killed guards are replaced after a cooldown. No bad-omen captain banner,
 * so killing the commander does not start vanilla raids. Sites are found when their vault chunk loads.
 */
final class FortressGarrison implements Listener {
    private record Site(World world, int x, int y, int z) { long key() { return ((long) (x >> 4) << 32) ^ ((z >> 4) & 0xffffffffL); } }

    private final DuneTerrain plugin;
    private final NamespacedKey guardKey, commanderKey;
    private final Map<String, Site> sites = new HashMap<>();
    private final Map<String, Long> cooldownUntil = new HashMap<>();
    private final Set<String> missing = new HashSet<>();
    private BukkitTask task;

    FortressGarrison(DuneTerrain plugin) {
        this.plugin = plugin;
        guardKey = new NamespacedKey(plugin, "harkonnen_guard"); commanderKey = new NamespacedKey(plugin, "harkonnen_commander");
    }

    void start() { task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 200L, 20L * plugin.getConfig().getInt("harkonnen-fortress.garrison.check-seconds", 20)); }
    void stop() { if (task != null) task.cancel(); }

    private String id(Site s) { return s.world().getName() + ":" + s.x() + ":" + s.z(); }

    @EventHandler public void load(ChunkLoadEvent e) {
        if (!e.getWorld().getName().equalsIgnoreCase("arrakis") || e.isNewChunk()) return;
        var anchor = HarkonnenFortress.outpostAt(plugin.getConfig(), e.getWorld().getSeed(), e.getChunk().getX(), e.getChunk().getZ());
        if (anchor != null) register(e.getWorld(), anchor);
    }
    @EventHandler public void unload(ChunkUnloadEvent e) {
        sites.values().removeIf(s -> s.world().equals(e.getWorld()) && (s.x() >> 4) == e.getChunk().getX() && (s.z() >> 4) == e.getChunk().getZ());
    }
    /** Called by the tick for newly generated chunks too, via a delayed scan of chunks that host an outpost. */
    private void register(World w, SietchLayout.Anchor anchor) {
        String mark = w.getName() + ":" + anchor.x() + ":" + anchor.z();
        if (missing.contains(mark)) return;
        for (int y = w.getMinHeight() + 4; y < w.getMaxHeight() - 4; y++) {
            var state = w.getBlockAt(anchor.x() + FortressPlan.CHEST_X, y, anchor.z() + FortressPlan.CHEST_Z).getState(false);
            if (state instanceof Chest chest && StructureCaches.VAULT.equals(chest.getPersistentDataContainer().get(StructureCaches.KEY, PersistentDataType.STRING))) {
                Site s = new Site(w, anchor.x(), y + 4, anchor.z());
                sites.put(id(s), s);
                return;
            }
        }
        missing.add(mark);
    }

    private void tick() {
        var c = plugin.getConfig();
        if (!c.getBoolean("harkonnen-fortress.garrison.enabled", true)) return;
        int cap = Math.max(0, c.getInt("harkonnen-fortress.garrison.guards", 8)), radius = Math.max(16, c.getInt("harkonnen-fortress.garrison.activation-radius", 72));
        long cooldown = c.getLong("harkonnen-fortress.garrison.respawn-seconds", 600) * 1000L, now = System.currentTimeMillis();
        for (World w : Bukkit.getWorlds()) {
            if (!w.getName().equalsIgnoreCase("arrakis")) continue;
            for (Player p : w.getPlayers()) {                                            // pick up sites whose chunk is already loaded around a player
                int pcx = p.getLocation().getBlockX() >> 4, pcz = p.getLocation().getBlockZ() >> 4;
                for (int dx = -4; dx <= 4; dx++) for (int dz = -4; dz <= 4; dz++) {
                    if (!w.isChunkLoaded(pcx + dx, pcz + dz)) continue;
                    var a = HarkonnenFortress.outpostAt(c, w.getSeed(), pcx + dx, pcz + dz);
                    if (a != null && !sites.containsKey(w.getName() + ":" + a.x() + ":" + a.z())) register(w, a);
                }
            }
        }
        for (Site s : new ArrayList<>(sites.values())) {
            var center = new Location(s.world(), s.x() + 0.5, s.y(), s.z() + 0.5);
            if (s.world().getNearbyPlayers(center, radius).isEmpty()) continue;
            int have = 0; boolean commander = false;
            for (Entity e : s.world().getNearbyEntities(center, 30, 24, 30, en -> en instanceof Pillager)) {
                var pdc = e.getPersistentDataContainer();
                if (pdc.has(guardKey, PersistentDataType.BYTE)) have++;
                if (pdc.has(commanderKey, PersistentDataType.BYTE)) commander = true;
            }
            if (have >= cap && commander) continue;
            Long until = cooldownUntil.get(id(s));
            if (until != null && now < until) continue;
            if (have == 0 && !commander && until == null) { fill(s, cap); cooldownUntil.put(id(s), now); continue; }   // first activation spawns immediately
            fill(s, cap);
            cooldownUntil.put(id(s), now + cooldown);
        }
    }

    private void fill(Site s, int cap) {
        Random rnd = new Random(s.key());
        int have = 0; boolean commander = false;
        for (Entity e : s.world().getNearbyEntities(new Location(s.world(), s.x(), s.y(), s.z()), 30, 24, 30, en -> en instanceof Pillager)) {
            if (e.getPersistentDataContainer().has(guardKey, PersistentDataType.BYTE)) have++;
            if (e.getPersistentDataContainer().has(commanderKey, PersistentDataType.BYTE)) commander = true;
        }
        int pad = s.y();
        if (!commander) spawn(s, FortressPlan.COMMANDER, pad, true);
        List<FortressPlan.Post> posts = new ArrayList<>(FortressPlan.GUARDS);
        Collections.shuffle(posts, rnd);
        for (int i = 0; have < cap && i < posts.size(); i++, have++) spawn(s, posts.get(i), pad, false);
    }

    private void spawn(Site s, FortressPlan.Post post, int p, boolean commander) {
        int y = switch (post.level()) { case 1 -> p + FortressPlan.TOWER_HEIGHT + 1; case 2 -> p + 6; case 3 -> p + 1; default -> p + 1; };
        var loc = new Location(s.world(), s.x() + post.x() + 0.5, y, s.z() + post.z() + 0.5);
        if (!s.world().isChunkLoaded(loc.getBlockX() >> 4, loc.getBlockZ() >> 4)) return;
        s.world().spawn(loc, Pillager.class, g -> {
            g.getPersistentDataContainer().set(commander ? commanderKey : guardKey, PersistentDataType.BYTE, (byte) 1);
            if (commander) g.getPersistentDataContainer().set(guardKey, PersistentDataType.BYTE, (byte) 1);
            g.customName(net.kyori.adventure.text.Component.text(commander ? "Harkonnen Commander" : "Harkonnen Guard",
                commander ? net.kyori.adventure.text.format.NamedTextColor.DARK_RED : net.kyori.adventure.text.format.NamedTextColor.GRAY));
            g.setCustomNameVisible(false); g.setPersistent(true); g.setRemoveWhenFarAway(false); g.setCanJoinRaid(false); g.setPatrolLeader(false);
            var max = g.getAttribute(Attribute.MAX_HEALTH);
            if (max != null) { max.setBaseValue(commander ? 48 : 28); g.setHealth(commander ? 48 : 28); }
            EntityEquipment eq = g.getEquipment();
            eq.setHelmet(dyed(Material.LEATHER_HELMET, 0x1b1b1f)); eq.setChestplate(dyed(Material.LEATHER_CHESTPLATE, commander ? 0x5b0d12 : 0x232329));
            eq.setLeggings(dyed(Material.LEATHER_LEGGINGS, 0x1b1b1f)); eq.setBoots(dyed(Material.LEATHER_BOOTS, 0x111114));
            eq.setHelmetDropChance(0f); eq.setChestplateDropChance(0f); eq.setLeggingsDropChance(0f); eq.setBootsDropChance(0f);
        });
    }

    private static ItemStack dyed(Material m, int rgb) {
        ItemStack i = new ItemStack(m); LeatherArmorMeta meta = (LeatherArmorMeta) i.getItemMeta(); meta.setColor(Color.fromRGB(rgb)); i.setItemMeta(meta); return i;
    }
}
