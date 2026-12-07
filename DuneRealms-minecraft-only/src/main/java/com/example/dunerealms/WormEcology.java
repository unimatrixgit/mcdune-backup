package com.example.dunerealms;

import java.util.*;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.Block;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.NotePlayEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.world.GenericGameEvent;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

/**
 * The Arrakis life cycle around the worm: spice blooms release ten sandtrout (Frog bodies), sandtrout become
 * Little Makers, a surviving Little Maker hatches into a young worm and leaves maker's spice behind, and rhythmic
 * vibration on open sand calls a worm the way vibration calls the Warden. Spice therefore has three forms:
 * spice blocks, suspicious sand deposits and maker's spice (eight spice when broken).
 */
final class WormEcology implements Listener, AutoCloseable {
    static final int MAKERS_SPICE_DROP = 8;
    private final DuneCore plugin;
    private final SandwormMobs worms;
    private final NamespacedKey makerKey, spiceKey;
    private final Map<UUID, WormLifeCycle.VibrationMeter> meters = new HashMap<>();
    private final Map<UUID, Long> cooldown = new HashMap<>();
    private final Set<UUID> summoning = new HashSet<>();
    private final List<org.bukkit.scheduler.BukkitTask> tasks = new ArrayList<>();
    private final Map<UUID, MakerSkin> skins = new HashMap<>();
    private final NamespacedKey skinKey;

    WormEcology(DuneCore plugin, SandwormMobs worms) {
        this.plugin = plugin; this.worms = worms;
        makerKey = new NamespacedKey(plugin, "little_maker_birth");
        spiceKey = new NamespacedKey(plugin, "makers_spice");
        skinKey = new NamespacedKey(plugin, "sandworm_model");
        Bukkit.getPluginManager().registerEvents(this, plugin);
        tasks.add(Bukkit.getScheduler().runTaskTimer(plugin, this::growMakers, 200L, 200L));
        tasks.add(Bukkit.getScheduler().runTaskTimer(plugin, this::naturalBloom, 6000L, 6000L));
        tasks.add(Bukkit.getScheduler().runTaskTimer(plugin, this::tickSkins, 2L, 2L));
        tasks.add(Bukkit.getScheduler().runTaskTimer(plugin, this::hunt, 10L, 10L));
    }

    @Override public void close() {
        HandlerList.unregisterAll(this);
        tasks.forEach(org.bukkit.scheduler.BukkitTask::cancel);
        tasks.clear();
        skins.values().forEach(MakerSkin::remove); skins.clear();
    }

    private World arrakis() { return Bukkit.getWorld("arrakis"); }
    private static boolean sand(Block b) {
        Material m = b.getType();
        return m == Material.SAND || m == Material.RED_SAND || m == Material.SUSPICIOUS_SAND;
    }
    private boolean isMaker(Entity e) { return e instanceof Frog && e.getPersistentDataContainer().has(makerKey, PersistentDataType.LONG); }
    private Material makersSpiceMaterial() {
        Material m = Material.matchMaterial(plugin.getConfig().getString("sandworms.blooms.makers-spice-block", "RAW_GOLD_BLOCK"));
        return m != null && m.isBlock() ? m : Material.RAW_GOLD_BLOCK;
    }

    // ---- spice bloom -> ten little makers ---------------------------------------------------------------------

    /** Releases {@link WormLifeCycle#MAKERS_PER_BLOOM} sandtrout around a bloom; returns how many were spawned. */
    int releaseMakers(Location center) {
        World w = center.getWorld();
        if (w == null || !w.getName().equals("arrakis")) return 0;
        int cap = plugin.getConfig().getInt("sandworms.blooms.makers-max", 400);
        long existing = w.getEntitiesByClass(Frog.class).stream().filter(this::isMaker).count();
        Random rng = java.util.concurrent.ThreadLocalRandom.current();
        int spawned = 0;
        for (int i = 0; i < WormLifeCycle.MAKERS_PER_BLOOM && existing + spawned < cap; i++) {
            double angle = rng.nextDouble() * Math.PI * 2, dist = 1 + rng.nextDouble() * 5;
            int x = center.getBlockX() + (int) Math.round(Math.cos(angle) * dist), z = center.getBlockZ() + (int) Math.round(Math.sin(angle) * dist);
            Location at = new Location(w, x + 0.5, w.getHighestBlockYAt(x, z) + 1, z + 0.5);
            Frog maker = w.spawn(at, Frog.class, a -> {
                a.getPersistentDataContainer().set(makerKey, PersistentDataType.LONG, System.currentTimeMillis());
                a.setRemoveWhenFarAway(false); a.setCustomNameVisible(true);
            });
            if (maker == null) continue;
            style(maker, WormLifeCycle.Stage.SANDTROUT);
            spawned++;
        }
        w.spawnParticle(Particle.CLOUD, center, 40, 3, 0.5, 3, 0.05);
        w.playSound(center, Sound.BLOCK_SAND_BREAK, 2f, 0.5f);
        return spawned;
    }

    /** Keeps one skin glued to every loaded sandtrout / Little Maker and swaps it when the creature changes stage. */
    private void tickSkins() {
        World w = arrakis();
        if (w == null) return;
        boolean sweep = Bukkit.getCurrentTick() % 20 < 2;
        if (sweep) for (Frog a : w.getEntitiesByClass(Frog.class)) {
            if (!isMaker(a) || !a.isValid()) continue;
            boolean grown = a.getPersistentDataContainer().get(makerKey, PersistentDataType.LONG) != null
                && WormLifeCycle.stage(worms.timing(), System.currentTimeMillis() - a.getPersistentDataContainer().get(makerKey, PersistentDataType.LONG)) == WormLifeCycle.Stage.LITTLE_MAKER;
            MakerSkin skin = skins.get(a.getUniqueId());
            if (skin != null && skin.isMaker() != grown) { skin.remove(); skin = null; }
            if (skin == null) {
                try { skins.put(a.getUniqueId(), new MakerSkin(a, grown, skinKey)); a.setInvisible(true); }
                catch (RuntimeException ex) { a.setInvisible(false); }
            }
        }
        skins.values().removeIf(skin -> !skin.tick());
    }

    // ---- predation: sandtrout eat jerboas and Chukka, and eating speeds their growth --------------------------------

    private static final NamespacedKey JERBOA = new NamespacedKey("dunerealms", "jerboa"), CHUKKA = new NamespacedKey("dunerealms", "chukka");
    private final Map<UUID, Integer> drowning = new HashMap<>();

    private static boolean isPrey(Entity e) {
        var pdc = e.getPersistentDataContainer();
        return e instanceof LivingEntity && (pdc.has(JERBOA, PersistentDataType.BYTE) || pdc.has(CHUKKA, PersistentDataType.BYTE));
    }

    private void hunt() {
        World w = arrakis();
        if (w == null) return;
        var timing = worms.timing();
        for (Frog maker : new ArrayList<>(w.getEntitiesByClass(Frog.class))) {
            Long born = maker.getPersistentDataContainer().get(makerKey, PersistentDataType.LONG);
            if (born == null || !maker.isValid()) continue;
            var stage = WormLifeCycle.stage(timing, System.currentTimeMillis() - born);
            boolean grown = stage == WormLifeCycle.Stage.LITTLE_MAKER;
            // Little Makers left in water drown, and the drowned maker gives up the Water of Life.
            if (grown && maker.getLocation().getBlock().getType() == Material.WATER) {
                if (drowning.merge(maker.getUniqueId(), 1, Integer::sum) >= 5) { drown(maker, null); continue; }
            } else drowning.remove(maker.getUniqueId());
            if (stage != WormLifeCycle.Stage.SANDTROUT && !grown) continue;
            double reach = grown ? 14 : 8;
            LivingEntity prey = null; double best = Double.MAX_VALUE;
            for (Entity near : maker.getNearbyEntities(reach, 4, reach)) {
                if (!isPrey(near) || !near.isValid()) continue;
                double d = near.getLocation().distanceSquared(maker.getLocation());
                if (d < best) { best = d; prey = (LivingEntity) near; }
            }
            if (prey == null) continue;
            if (best <= 2.5) {
                prey.damage(grown ? 5 : 2, maker);
                if (prey.isDead() || !prey.isValid()) feed(maker, born);
            } else maker.getPathfinder().moveTo(prey, 1.3);
        }
    }

    /** A meal ages the creature by a quarter of an hour, so well-fed makers hatch sooner. */
    private void feed(Frog maker, long born) {
        maker.getPersistentDataContainer().set(makerKey, PersistentDataType.LONG, born - 15L * 60_000L);
        maker.getWorld().playSound(maker.getLocation(), Sound.ENTITY_FROG_EAT, 1f, 0.6f);
        maker.getWorld().spawnParticle(Particle.CRIMSON_SPORE, maker.getLocation().add(0, 0.5, 0), 12, 0.3, 0.2, 0.3, 0);
    }

    // ---- Water of Life: a drowned Little Maker -----------------------------------------------------------------

    ItemStack waterOfLife() {
        ItemStack item = new ItemStack(Material.POTION);
        if (item.getItemMeta() instanceof org.bukkit.inventory.meta.PotionMeta meta) {
            meta.setDisplayName(ChatColor.AQUA + "Water of Life");
            meta.setLore(List.of(ChatColor.GRAY + "The bile of a drowned Little Maker.", ChatColor.DARK_RED + "Fatal to all but the one who can change it."));
            meta.setColor(Color.fromRGB(0x7fe8ff));
            meta.setEnchantmentGlintOverride(true);
            meta.getPersistentDataContainer().set(new NamespacedKey(plugin, "water_of_life"), PersistentDataType.BYTE, (byte) 1);
            item.setItemMeta(meta);
        }
        return item;
    }

    private void drown(Frog maker, Player by) {
        Location at = maker.getLocation();
        drowning.remove(maker.getUniqueId());
        MakerSkin skin = skins.remove(maker.getUniqueId());
        if (skin != null) skin.remove();
        maker.remove();
        World w = at.getWorld();
        w.dropItemNaturally(at.clone().add(0, 0.5, 0), waterOfLife());
        w.spawnParticle(Particle.BUBBLE_POP, at, 40, 0.5, 0.4, 0.5, 0.05);
        w.spawnParticle(Particle.END_ROD, at, 20, 0.4, 0.5, 0.4, 0.02);
        w.playSound(at, Sound.ENTITY_GENERIC_SPLASH, 1.2f, 0.5f);
        if (by != null) by.sendMessage(ChatColor.AQUA + "The Little Maker drowns, and the Water of Life gathers.");
    }

    /** Pouring a bucket of water over a Little Maker drowns it on the spot. */
    @EventHandler public void onDrownRitual(PlayerInteractEntityEvent event) {
        if (!(event.getRightClicked() instanceof Frog maker) || !isMaker(maker)) return;
        Player p = event.getPlayer();
        var held = p.getInventory().getItem(event.getHand());
        if (held == null || held.getType() != Material.WATER_BUCKET) return;
        Long born = maker.getPersistentDataContainer().get(makerKey, PersistentDataType.LONG);
        event.setCancelled(true);
        if (born == null || WormLifeCycle.stage(worms.timing(), System.currentTimeMillis() - born) != WormLifeCycle.Stage.LITTLE_MAKER) {
            p.sendMessage(ChatColor.GRAY + "Only a Little Maker yields the Water of Life; this one is too small."); return;
        }
        if (p.getGameMode() != GameMode.CREATIVE) p.getInventory().setItem(event.getHand(), new ItemStack(Material.BUCKET));
        drown(maker, p);
    }

    private void style(Frog maker, WormLifeCycle.Stage stage) {
        boolean trout = stage == WormLifeCycle.Stage.SANDTROUT;
        maker.setCustomName(ChatColor.GOLD + (trout ? "Sandtrout" : "Little Maker"));
        var scale = maker.getAttribute(Attribute.SCALE);
        if (scale != null) scale.setBaseValue(trout ? 0.8 : 1.0);
    }

    private void growMakers() {
        World w = arrakis();
        if (w == null) return;
        var timing = worms.timing();
        double survival = plugin.getConfig().getDouble("sandworms.blooms.survival-chance", 0.1);
        Random rng = java.util.concurrent.ThreadLocalRandom.current();
        for (Frog maker : new ArrayList<>(w.getEntitiesByClass(Frog.class))) {
            Long born = maker.getPersistentDataContainer().get(makerKey, PersistentDataType.LONG);
            if (born == null || !maker.isValid() || !w.isChunkLoaded(maker.getLocation().getBlockX() >> 4, maker.getLocation().getBlockZ() >> 4)) continue;
            long age = System.currentTimeMillis() - born;
            var stage = WormLifeCycle.stage(timing, age);
            if (stage == WormLifeCycle.Stage.SANDTROUT || stage == WormLifeCycle.Stage.LITTLE_MAKER) { style(maker, stage); continue; }
            Location at = maker.getLocation();
            maker.remove();
            if (rng.nextDouble() <= survival) hatch(at, born + timing.wormStart());
            else w.spawnParticle(Particle.CLOUD, at, 8, 0.3, 0.2, 0.3, 0.02); // returned to the sand
        }
    }

    /** A Little Maker becomes a young worm and leaves maker's spice behind. */
    private void hatch(Location at, long birth) {
        World w = at.getWorld();
        int x = at.getBlockX(), z = at.getBlockZ(), y = w.getHighestBlockYAt(x, z);
        Block ground = w.getBlockAt(x, y, z);
        if (sand(ground)) markMakersSpice(ground);
        Player nearest = w.getPlayers().stream().filter(p -> p.getLocation().distanceSquared(at) < 96 * 96)
            .min(Comparator.comparingDouble(p -> p.getLocation().distanceSquared(at))).orElse(null);
        plugin.spawnSandworm(new Location(w, x + 0.5, y + 2, z + 0.5), nearest, birth);
    }

    // ---- maker's spice: marked blocks that drop eight spice ---------------------------------------------------

    private List<String> marks(org.bukkit.Chunk chunk) {
        String raw = chunk.getPersistentDataContainer().get(spiceKey, PersistentDataType.STRING);
        return raw == null || raw.isEmpty() ? new ArrayList<>() : new ArrayList<>(Arrays.asList(raw.split(";")));
    }
    private static String code(Block b) { return b.getX() + "," + b.getY() + "," + b.getZ(); }
    private void saveMarks(org.bukkit.Chunk chunk, List<String> list) {
        PersistentDataContainer pdc = chunk.getPersistentDataContainer();
        if (list.isEmpty()) pdc.remove(spiceKey); else pdc.set(spiceKey, PersistentDataType.STRING, String.join(";", list));
    }
    void markMakersSpice(Block b) {
        b.setType(makersSpiceMaterial());
        List<String> list = marks(b.getChunk());
        if (!list.contains(code(b))) { list.add(code(b)); saveMarks(b.getChunk(), list); }
    }
    boolean isMakersSpice(Block b) { return b.getType() == makersSpiceMaterial() && marks(b.getChunk()).contains(code(b)); }
    private boolean unmark(Block b) {
        List<String> list = marks(b.getChunk());
        boolean had = list.remove(code(b));
        if (had) saveMarks(b.getChunk(), list);
        return had;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onMakersSpiceBreak(BlockBreakEvent event) {
        Block b = event.getBlock();
        if (!b.getWorld().getName().equals("arrakis") || !isMakersSpice(b)) return;
        unmark(b);
        event.setDropItems(false); event.setExpToDrop(0);
        Player p = event.getPlayer();
        b.getWorld().dropItemNaturally(b.getLocation().add(0.5, 0.5, 0.5), plugin.createMinedSpice(p, MAKERS_SPICE_DROP, b.getLocation()));
    }

    @EventHandler(ignoreCancelled = true) public void onExplode(EntityExplodeEvent event) {
        event.blockList().removeIf(b -> b.getWorld().getName().equals("arrakis") && isMakersSpice(b));
    }

    @EventHandler public void onMakerDeath(EntityDeathEvent event) {
        if (isMaker(event.getEntity())) { event.getDrops().clear(); event.setDroppedExp(0); }
    }

    // ---- blooms ------------------------------------------------------------------------------------------------

    /** Blooms also rise on their own, not only where a worm has fallen. */
    private void naturalBloom() {
        World w = arrakis();
        if (w == null || w.getPlayers().isEmpty()) return;
        Random rng = java.util.concurrent.ThreadLocalRandom.current();
        // Keep the cycle alive on its own: when worms and young are scarce, blooms rise much more often,
        // and a desert with neither always gets one, so Arrakis restocks itself without any command.
        long worms = w.getEntitiesByClass(org.bukkit.entity.Sniffer.class).stream().filter(plugin::isWorm).count();
        long young = w.getEntitiesByClass(Frog.class).stream().filter(this::isMaker).count();
        double standing = worms + young / (double) WormLifeCycle.MAKERS_PER_BLOOM;
        double chance = plugin.getConfig().getDouble("sandworms.blooms.natural-chance", 0.15);
        if (standing == 0) chance = 1.0;
        else if (standing < plugin.getConfig().getInt("sandworms.blooms.population-target", 3)) chance = Math.min(1.0, chance * 4);
        if (rng.nextDouble() > chance) return;
        Player player = w.getPlayers().get(rng.nextInt(w.getPlayers().size()));
        for (int attempt = 0; attempt < 8; attempt++) {
            double angle = rng.nextDouble() * Math.PI * 2;
            int dist = 60 + rng.nextInt(60);
            int x = player.getLocation().getBlockX() + (int) (Math.cos(angle) * dist), z = player.getLocation().getBlockZ() + (int) (Math.sin(angle) * dist);
            if (!w.isChunkLoaded(x >> 4, z >> 4)) continue;
            int y = w.getHighestBlockYAt(x, z);
            Material m = w.getBlockAt(x, y, z).getType();
            if (m != Material.SAND && m != Material.RED_SAND) continue;
            plugin.generateWormSpiceField(new Location(w, x + 0.5, y + 1, z + 0.5), false);
            return;
        }
    }

    // ---- warden-style vibration summon --------------------------------------------------------------------------

    @EventHandler(ignoreCancelled = true) public void onVibration(GenericGameEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        int weight = WormLifeCycle.weight(event.getEvent().getKey().getKey());
        if (weight > 0) feel(player, weight);
    }

    /** A note block played on the sand acts as a thumper. */
    @EventHandler(ignoreCancelled = true) public void onThump(NotePlayEvent event) {
        Block b = event.getBlock();
        if (!b.getWorld().getName().equals("arrakis")) return;
        for (Player p : b.getWorld().getPlayers())
            if (p.getLocation().distanceSquared(b.getLocation()) <= 100) feel(p, WormLifeCycle.weight("note_block_play"));
    }

    private void feel(Player player, int weight) {
        var cfg = plugin.getConfig();
        if (!cfg.getBoolean("sandworms.enabled", true) || !cfg.getBoolean("sandworms.vibration.enabled", true)) return;
        if (!player.getWorld().getName().equals("arrakis") || player.getGameMode() == GameMode.SPECTATOR) return;
        // Only open sand carries the rhythm; rock and sneaking (which makes no vibration) keep a player safe.
        if (!sand(player.getLocation().clone().subtract(0, 0.5, 0).getBlock())) return;
        if (!WormLifeCycle.heard("Fremen".equals(plugin.factionOf(player.getUniqueId())), cfg.getDouble("sandworms.vibration.fremen-chance", 0.0005),
            java.util.concurrent.ThreadLocalRandom.current().nextDouble())) return;
        var meter = meters.computeIfAbsent(player.getUniqueId(), id -> new WormLifeCycle.VibrationMeter());
        double threshold = Math.max(10, cfg.getDouble("sandworms.vibration.threshold", 120));
        double score = meter.add(System.currentTimeMillis(), weight, cfg.getDouble("sandworms.vibration.decay-per-second", 2));
        if (score >= threshold / 2) worms.attract(player, cfg.getDouble("sandworms.vibration.range", 64));
        long now = System.currentTimeMillis();
        if (score < threshold || summoning.contains(player.getUniqueId()) || cooldown.getOrDefault(player.getUniqueId(), 0L) > now) return;
        boolean nearby = player.getWorld().getNearbyEntities(player.getLocation(), 80, 48, 80).stream().anyMatch(plugin::isWorm);
        if (nearby) return;
        meter.reset();
        cooldown.put(player.getUniqueId(), now + Math.max(30, cfg.getLong("sandworms.vibration.cooldown-seconds", 600)) * 1000L);
        summon(player);
    }

    /** Sculk-style warning, three seconds of rumbling, then the worm rises out of the dunes. */
    private void summon(Player player) {
        UUID id = player.getUniqueId();
        summoning.add(id);
        World w = player.getWorld();
        player.sendActionBar(net.kyori.adventure.text.Component.text("The sand trembles... something is listening.", net.kyori.adventure.text.format.NamedTextColor.GOLD));
        w.playSound(player.getLocation(), Sound.BLOCK_SCULK_SHRIEKER_SHRIEK, 1.5f, 0.5f);
        w.playSound(player.getLocation(), Sound.ENTITY_WARDEN_LISTENING_ANGRY, 1.5f, 0.6f);
        w.spawnParticle(Particle.SCULK_SOUL, player.getLocation(), 30, 1.5, 0.2, 1.5, 0.02);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            summoning.remove(id);
            if (!player.isOnline() || !player.getWorld().equals(w)) return;
            Random rng = java.util.concurrent.ThreadLocalRandom.current();
            for (int attempt = 0; attempt < 12; attempt++) {
                double angle = rng.nextDouble() * Math.PI * 2;
                int dist = 24 + rng.nextInt(17);
                int x = player.getLocation().getBlockX() + (int) (Math.cos(angle) * dist), z = player.getLocation().getBlockZ() + (int) (Math.sin(angle) * dist);
                if (!w.isChunkLoaded(x >> 4, z >> 4)) continue;
                int y = w.getHighestBlockYAt(x, z);
                Material m = w.getBlockAt(x, y, z).getType();
                if (m != Material.SAND && m != Material.RED_SAND) continue;
                plugin.spawnSandworm(new Location(w, x + 0.5, y + 1, z + 0.5), player, 0L);
                return;
            }
        }, 60L);
    }
}
