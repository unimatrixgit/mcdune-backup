package com.example.dunerealms;

import java.util.*;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.Block;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.NotePlayEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.world.GenericGameEvent;
import org.bukkit.event.world.ChunkPopulateEvent;
import org.bukkit.event.player.PlayerQuitEvent;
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
    private static final NamespacedKey BOOTSTRAP = new NamespacedKey("dunerealms", "salusa_cycle_bootstrap");
    private final DuneCore plugin;
    private final SandwormMobs worms;
    private final NamespacedKey makerKey, spiceKey;
    private final WormMakerModels makerModels;
    private final MakerEcologyActions makerActions;
    private final Map<UUID, WormLifeCycle.VibrationMeter> meters = new HashMap<>();
    private final Map<UUID, Long> cooldown = new HashMap<>();
    private final Set<UUID> summoning = new HashSet<>();
    private final Map<UUID, BlockBreakEvent> harvests = new HashMap<>();
    private final Map<UUID, org.bukkit.scheduler.BukkitTask> delayed = new HashMap<>();
    private final List<Bloom> blooms = new ArrayList<>();
    private final List<org.bukkit.scheduler.BukkitTask> tasks = new ArrayList<>();

    WormEcology(DuneCore plugin, SandwormMobs worms) {
        this.plugin = plugin; this.worms = worms;
        makerKey = new NamespacedKey(plugin, "little_maker_birth");
        spiceKey = new NamespacedKey(plugin, "makers_spice");
        makerModels = new WormMakerModels(plugin, makerKey, worms.profile());
        makerActions = new MakerEcologyActions(plugin, worms, makerKey);
        Bukkit.getPluginManager().registerEvents(this, plugin);
        tasks.add(Bukkit.getScheduler().runTaskTimer(plugin, this::growMakers, 200L, 200L));
        tasks.add(Bukkit.getScheduler().runTaskTimer(plugin, this::restock, 6000L, 6000L));
        World world = wormWorld();
        if (world != null) {
            for (Armadillo legacy : new ArrayList<>(world.getEntitiesByClass(Armadillo.class))) migrateLegacy(legacy);
            for (Frog maker : world.getEntitiesByClass(Frog.class)) restoreMakerModel(maker);
        }
    }

    static void closeIfPresent(WormEcology ecology) { if (ecology != null) ecology.close(); }
    static int naturalCap(DuneCore plugin) {
        int max = plugin.getConfig().getInt("sandworms.max-per-world", 0);
        return max <= 0 ? Integer.MAX_VALUE : max;
    }

    @Override public void close() {
        HandlerList.unregisterAll(this);
        makerModels.close();
        makerActions.close();
        tasks.forEach(org.bukkit.scheduler.BukkitTask::cancel);
        tasks.clear();
        delayed.values().forEach(org.bukkit.scheduler.BukkitTask::cancel); delayed.clear();
        blooms.forEach(org.bukkit.scheduler.BukkitRunnable::cancel); blooms.clear();
        meters.clear(); cooldown.clear(); summoning.clear(); harvests.clear();
    }

    private World wormWorld() { return worms.profile().world(); }
    private static boolean sand(Block b) {
        Material m = b.getType();
        return m == Material.SAND || m == Material.RED_SAND || m == Material.SUSPICIOUS_SAND;
    }
    private boolean isMaker(Entity e) { return e instanceof Frog && e.getPersistentDataContainer().has(makerKey, PersistentDataType.LONG); }
    private long youngCount(World world) {
        return world.getLivingEntities().stream().filter(e -> (e instanceof Frog || e instanceof Armadillo)
            && e.isValid() && !e.isDead() && e.getPersistentDataContainer().has(makerKey, PersistentDataType.LONG)).count();
    }

    private void migrateLegacy(Armadillo legacy) {
        Long birth = legacy.getPersistentDataContainer().get(makerKey, PersistentDataType.LONG);
        if (birth == null || !legacy.isValid() || legacy.isDead() || !worms.profile().contains(legacy.getWorld())) return;
        legacy.setInvisible(true);
        Frog replacement = legacy.getWorld().spawn(legacy.getLocation(), Frog.class, frog -> {
            frog.getPersistentDataContainer().set(makerKey, PersistentDataType.LONG, birth);
            NamespacedKey survivor = new NamespacedKey(plugin, "maker_survivor");
            Byte chosen = legacy.getPersistentDataContainer().get(survivor, PersistentDataType.BYTE);
            if (chosen != null) frog.getPersistentDataContainer().set(survivor, PersistentDataType.BYTE, chosen);
            frog.setRemoveWhenFarAway(false); frog.setCustomNameVisible(true); frog.setInvisible(true);
        });
        if (replacement != null && replacement.isValid() && !replacement.isDead()) {
            double ratio = legacy.getHealth() / Math.max(1, legacy.getAttribute(Attribute.MAX_HEALTH).getValue());
            double maximum = replacement.getAttribute(Attribute.MAX_HEALTH).getValue();
            replacement.setHealth(Math.max(.01, Math.min(maximum, maximum * ratio)));
            style(replacement, WormLifeCycle.stage(worms.timing(), System.currentTimeMillis() - birth)); legacy.remove();
        }
    }
    private Material makersSpiceMaterial() {
        return worms.profile() == WormWorldProfile.SALUSA ? Material.SUSPICIOUS_GRAVEL : Material.SUSPICIOUS_SAND;
    }

    // ---- spice bloom -> ten little makers ---------------------------------------------------------------------

    /** Releases {@link WormLifeCycle#MAKERS_PER_BLOOM} sandtrout around a bloom; returns how many were spawned. */
    int releaseMakers(Location center) {
        World w = center.getWorld();
        if (!worms.profile().contains(w)) return 0;
        if (!WormHabitat.unclaimed(w, center.getBlockX() - 6, center.getBlockZ() - 6, center.getBlockX() + 6, center.getBlockZ() + 6)) return 0;
        int cap = plugin.getConfig().getInt("sandworms.blooms.makers-max", 400);
        long existing = youngCount(w);
        Random rng = java.util.concurrent.ThreadLocalRandom.current();
        int spawned = 0;
        for (int i = 0; i < WormLifeCycle.MAKERS_PER_BLOOM && existing + spawned < cap; i++) {
            double angle = rng.nextDouble() * Math.PI * 2, dist = 1 + rng.nextDouble() * 5;
            int x = center.getBlockX() + (int) Math.round(Math.cos(angle) * dist), z = center.getBlockZ() + (int) Math.round(Math.sin(angle) * dist);
            if (!w.isChunkLoaded(x >> 4, z >> 4)) continue;
            Location at = new Location(w, x + 0.5, w.getHighestBlockYAt(x, z) + 1, z + 0.5);
            Frog maker = w.spawn(at, Frog.class, a -> {
                a.getPersistentDataContainer().set(makerKey, PersistentDataType.LONG, System.currentTimeMillis());
                a.setRemoveWhenFarAway(false); a.setCustomNameVisible(true); a.setInvisible(true);
            });
            if (maker == null || !maker.isValid() || maker.isDead()) continue;
            style(maker, WormLifeCycle.Stage.SANDTROUT);
            spawned++;
        }
        w.spawnParticle(Particle.CLOUD, center, 40, 3, 0.5, 3, 0.05);
        w.playSound(center, Sound.BLOCK_SAND_BREAK, 2f, 0.5f);
        return spawned;
    }

    /** One machine-bred sandtrout, on a worm planet only, under the same global cap as bloom releases. */
    boolean breedSandtrout(Location at) {
        World w = at.getWorld();
        if (w == null || !worms.profile().contains(w) || !w.isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4)) return false;
        if (youngCount(w) >= plugin.getConfig().getInt("sandworms.blooms.makers-max", 400)) return false;
        Frog maker = w.spawn(at, Frog.class, a -> {
            a.getPersistentDataContainer().set(makerKey, PersistentDataType.LONG, System.currentTimeMillis());
            a.setRemoveWhenFarAway(false); a.setCustomNameVisible(true); a.setInvisible(true);
        });
        if (maker == null || !maker.isValid() || maker.isDead()) return false;
        style(maker, WormLifeCycle.Stage.SANDTROUT);
        return true;
    }

    private void style(Frog maker, WormLifeCycle.Stage stage) {
        boolean trout = stage == WormLifeCycle.Stage.SANDTROUT;
        maker.setCustomName(ChatColor.GOLD + (trout ? "Sandtrout" : "Little Maker"));
        maker.setInvisible(true);
        var scale = maker.getAttribute(Attribute.SCALE);
        if (scale != null) scale.setBaseValue(trout ? 0.8 : 1.0);
        makerModels.show(maker, stage);
    }

    private void restoreMakerModel(Frog maker) {
        Long born = maker.getPersistentDataContainer().get(makerKey, PersistentDataType.LONG);
        if (born != null && maker.isValid()) style(maker, WormLifeCycle.stage(worms.timing(), System.currentTimeMillis() - born));
    }

    @EventHandler public void makerLoaded(com.destroystokyo.paper.event.entity.EntityAddToWorldEvent event) {
        if (event.getEntity() instanceof Frog maker && isMaker(maker))
            Bukkit.getScheduler().runTask(plugin, () -> restoreMakerModel(maker));
        else if (event.getEntity() instanceof Armadillo legacy && legacy.getPersistentDataContainer().has(makerKey, PersistentDataType.LONG))
            Bukkit.getScheduler().runTask(plugin, () -> migrateLegacy(legacy));
    }

    private void growMakers() {
        World w = wormWorld();
        if (w == null) return;
        for (Armadillo legacy : new ArrayList<>(w.getEntitiesByClass(Armadillo.class))) migrateLegacy(legacy);
        var timing = worms.timing();
        double survival = plugin.getConfig().getDouble("sandworms.blooms.survival-chance", 0.2);
        Random rng = java.util.concurrent.ThreadLocalRandom.current();
        for (Frog maker : new ArrayList<>(w.getEntitiesByClass(Frog.class))) {
            Long born = maker.getPersistentDataContainer().get(makerKey, PersistentDataType.LONG);
            if (born == null || !maker.isValid() || !w.isChunkLoaded(maker.getLocation().getBlockX() >> 4, maker.getLocation().getBlockZ() >> 4)) continue;
            long age = System.currentTimeMillis() - born;
            var stage = WormLifeCycle.stage(timing, age);
            if (stage == WormLifeCycle.Stage.SANDTROUT || stage == WormLifeCycle.Stage.LITTLE_MAKER) { style(maker, stage); continue; }
            Location at = maker.getLocation();
            if (stage == WormLifeCycle.Stage.EXPIRED) { maker.remove(); continue; }
            Byte selected = maker.getPersistentDataContainer().get(new NamespacedKey(plugin, "maker_survivor"), PersistentDataType.BYTE);
            if (selected == null) {
                selected = (byte) (rng.nextDouble() < Math.max(0, Math.min(1, survival)) ? 1 : 0);
                maker.getPersistentDataContainer().set(new NamespacedKey(plugin, "maker_survivor"), PersistentDataType.BYTE, selected);
            }
            if (selected == 1) { if (hatch(at, born)) maker.remove(); }
            else { maker.remove(); w.spawnParticle(Particle.CLOUD, at, 8, 0.3, 0.2, 0.3, 0.02); }
        }
    }

    /** A Little Maker becomes a young worm and leaves maker's spice behind. */
    private boolean hatch(Location at, long birth) {
        World w = at.getWorld();
        if (w == null || !w.isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4)) return false;
        if (!WormHabitat.unclaimed(w, at.getBlockX() - 2, at.getBlockZ() - 2, at.getBlockX() + 2, at.getBlockZ() + 2)) return false;
        int x = at.getBlockX(), z = at.getBlockZ(), y = w.getHighestBlockYAt(x, z);
        Block ground = w.getBlockAt(x, y, z);
        Player nearest = w.getPlayers().stream().filter(p -> p.getLocation().distanceSquared(at) < 96 * 96)
            .filter(p -> worms.profile() == WormWorldProfile.SALUSA || !GodwormEquipment.wearing(p))
            .min(Comparator.comparingDouble(p -> p.getLocation().distanceSquared(at))).orElse(null);
        Sniffer worm = spawnWorm(new Location(w, x + 0.5, y + 2, z + 0.5), nearest, birth);
        if (worm == null || !worm.isValid() || worm.isDead()) return false;
        if (sand(ground)) markMakersSpice(ground);
        return true;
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
        if (MachineDepositGeneration.place(b, makersSpiceMaterial())) mark(b);
    }
    private void mark(Block b) {
        List<String> list = marks(b.getChunk());
        if (!list.contains(code(b))) { list.add(code(b)); saveMarks(b.getChunk(), list); }
    }
    private boolean harvestable(Material material) {
        return material == makersSpiceMaterial()
            || worms.profile() == WormWorldProfile.SALUSA && material == Material.SUSPICIOUS_GRAVEL;
    }

    boolean isMakersSpice(Block b) {
        return worms.profile().contains(b.getWorld()) && harvestable(b.getType()) && marks(b.getChunk()).contains(code(b));
    }
    private boolean unmark(Block b) {
        List<String> list = marks(b.getChunk());
        boolean had = list.remove(code(b));
        if (had) saveMarks(b.getChunk(), list);
        return had;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onMakersSpiceBreak(BlockBreakEvent event) {
        if (event instanceof MachineHarvest.AutomationBreakEvent) return;
        if (event.isCancelled()) return;
        Block b = event.getBlock();
        if (!worms.profile().contains(b.getWorld()) || !isMakersSpice(b)) return;
        Player p = event.getPlayer();
        if (p.getGameMode() != GameMode.SURVIVAL && p.getGameMode() != GameMode.ADVENTURE) return;
        harvests.put(p.getUniqueId(), event);
        Bukkit.getScheduler().runTask(plugin, () -> harvests.remove(p.getUniqueId(), event));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void finishMakersSpice(BlockDropItemEvent event) {
        if (event.isCancelled()) return;
        Player p = event.getPlayer();
        BlockBreakEvent original = harvests.get(p.getUniqueId());
        Block b = event.getBlock();
        if (original == null || original.isCancelled() || !original.getBlock().equals(b)
            || !harvestable(event.getBlockState().getType()) || !b.getType().isAir()
            || !marks(b.getChunk()).contains(code(b))) return;
        harvests.remove(p.getUniqueId(), original);
        event.getItems().clear();
        unmark(b);
        if (worms.profile() == WormWorldProfile.SALUSA) {
            int amount = event.getBlockState().getType() == Material.SUSPICIOUS_GRAVEL ? 1 : MAKERS_SPICE_DROP;
            b.getWorld().dropItemNaturally(b.getLocation().add(.5, .5, .5), SalusaWorms.lightSpice(amount));
        } else plugin.harvestWithEvidence(original, () -> b.getWorld().dropItemNaturally(b.getLocation().add(.5, .5, .5), plugin.createMinedSpice(p, MAKERS_SPICE_DROP, b.getLocation())));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void placed(BlockPlaceEvent event) { if (worms.profile().contains(event.getBlock().getWorld())) unmark(event.getBlock()); }
    @EventHandler(ignoreCancelled = true)
    public void exploded(BlockExplodeEvent event) { event.blockList().removeIf(this::isMakersSpice); }
    @EventHandler(ignoreCancelled = true)
    public void piston(BlockPistonExtendEvent event) { if (event.getBlocks().stream().anyMatch(this::isMakersSpice)) event.setCancelled(true); }
    @EventHandler(ignoreCancelled = true)
    public void piston(BlockPistonRetractEvent event) { if (event.getBlocks().stream().anyMatch(this::isMakersSpice)) event.setCancelled(true); }
    @EventHandler public void quit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId(); meters.remove(id); cooldown.remove(id); summoning.remove(id); harvests.remove(id);
        var task = delayed.remove(id); if (task != null) task.cancel();
    }

    @EventHandler(ignoreCancelled = true) public void onExplode(EntityExplodeEvent event) {
        event.blockList().removeIf(b -> worms.profile().contains(b.getWorld()) && isMakersSpice(b));
    }

    @EventHandler public void onMakerDeath(EntityDeathEvent event) {
        if (isMaker(event.getEntity())) { event.getDrops().clear(); event.setDroppedExp(0); }
    }

    // ---- blooms ------------------------------------------------------------------------------------------------

    /** Restock only a scarce loaded population; ordinary natural placements retain their rare world grid. */
    private boolean lifecycleEnabled() {
        return plugin.getConfig().getBoolean(worms.profile() == WormWorldProfile.SALUSA ? "salusa.worms-enabled" : "sandworms.enabled", true);
    }

    private void restock() {
        World world = wormWorld();
        if (world == null || world.getPlayers().isEmpty() || !blooms.isEmpty()
            || !lifecycleEnabled()
            || !plugin.getConfig().getBoolean(worms.profile() == WormWorldProfile.SALUSA
                ? "salusa.restock-enabled" : "sandworms.blooms.restock-enabled", true)) return;
        long adults = world.getEntitiesByClass(Sniffer.class).stream().filter(e -> e.isValid() && !e.isDead() && worms.isWorm(e)).count();
        double standing = adults + youngCount(world) / (double) WormLifeCycle.MAKERS_PER_BLOOM;
        if (standing >= Math.max(1, plugin.getConfig().getInt("sandworms.blooms.population-target", 3))) return;
        double chance = plugin.getConfig().getDouble("sandworms.blooms.natural-chance", 0.15);
        if (!Double.isFinite(chance)) chance = 0.15;
        chance = standing == 0 ? 1 : Math.max(0, Math.min(1, chance * 4));
        Random random = java.util.concurrent.ThreadLocalRandom.current();
        if (random.nextDouble() >= chance) return;
        Player player = world.getPlayers().get(random.nextInt(world.getPlayers().size()));
        for (int attempt = 0; attempt < 12; attempt++) {
            double angle = random.nextDouble() * Math.PI * 2; int distance = 60 + random.nextInt(61);
            int x = player.getLocation().getBlockX() + (int) (Math.cos(angle) * distance), z = player.getLocation().getBlockZ() + (int) (Math.sin(angle) * distance);
            if (!world.isChunkLoaded(x >> 4, z >> 4) || !WormHabitat.unclaimed(world, x - 6, z - 6, x + 6, z + 6)) continue;
            Block ground = world.getHighestBlockAt(x, z);
            if (!world.getWorldBorder().isInside(ground.getLocation()) || (ground.getType() != Material.SAND && ground.getType() != Material.RED_SAND)) continue;
            startNaturalBloom(ground.getLocation().add(.5, 1, .5)); return;
        }
    }

    private Sniffer spawnWorm(Location at, Player target, long birth) {
        return worms.profile() == WormWorldProfile.SALUSA ? worms.spawn(at, target, birth) : plugin.spawnSandworm(at, target, birth);
    }

    private void startNaturalBloom(Location at) {
        if (worms.profile() == WormWorldProfile.SALUSA) lightBloom(at, false, 1);
        else plugin.generateWormSpiceField(at, false);
    }

    void lightBloom(Location at, boolean fallen, double factor) {
        if (worms.profile() != WormWorldProfile.SALUSA) return;
        int target = Math.max(1, (int) Math.ceil(plugin.getConfig().getInt("salusa.bloom-deposits", 96) * factor));
        bloom(at, fallen, 0, Math.min(256, target));
    }

    String bootstrapStatus(World world) {
        String completed = world.getPersistentDataContainer().get(BOOTSTRAP, PersistentDataType.STRING);
        if (completed != null) return "complete (" + completed + ")";
        if (blooms.stream().anyMatch(bloom -> bloom.bootstrap)) return "queued";
        return "not started";
    }

    boolean bootstrap(Location center) {
        World world = center.getWorld();
        if (worms.profile() != WormWorldProfile.SALUSA || !worms.profile().contains(world)
            || !lifecycleEnabled() || !blooms.isEmpty() || world.getPersistentDataContainer().has(BOOTSTRAP)) return false;
        int target = Math.min(256, Math.max(1, plugin.getConfig().getInt("salusa.bloom-deposits", 96)));
        enqueueBloom(center, false, 0, target, true);
        return true;
    }

    void bloom(Location center, boolean fallen, int price, int target) {
        enqueueBloom(center, fallen, price, target, false);
    }

    private void enqueueBloom(Location center, boolean fallen, int price, int target, boolean bootstrap) {
        if (!worms.profile().contains(center.getWorld()) || blooms.size() >= 4) return;
        if (worms.profile() == WormWorldProfile.ARRAKIS) {
            var terrain = org.bukkit.Bukkit.getPluginManager().getPlugin("DuneTerrain");
            if (terrain == null || !terrain.isEnabled()) return;
            try {
                if (!Boolean.TRUE.equals(terrain.getClass().getMethod("reserveWormBloom", Location.class)
                        .invoke(terrain, center))) return;
            } catch (ReflectiveOperationException ex) {
                plugin.getLogger().warning("Arrakis bloom reservation failed: " + ex);
                return;
            }
        }
        Bloom bloom = new Bloom(center.clone(), fallen, price, Math.min(256000, Math.max(1, target)), bootstrap);
        blooms.add(bloom);
        bloom.runTaskTimer(plugin, 1, 1);
    }

    /** Bounded loaded-only surface edits; existing claims and structures are never replaced. */
    private final class Bloom extends org.bukkit.scheduler.BukkitRunnable {
        final Location center;
        final boolean fallen, bootstrap;
        final int price, target, radius;
        final Map<Long, Boolean> permitted = new HashMap<>();
        int dx, dz, placed;
        Bloom(Location center, boolean fallen, int price, int target, boolean bootstrap) {
            this.bootstrap = bootstrap;
            this.center = center; this.fallen = fallen; this.price = price; this.target = target;
            radius = Math.max(8, (int) Math.ceil(Math.sqrt(target / Math.PI)) + 5);
            dx = -radius; dz = -radius;
        }
        @Override public void run() {
            World w = center.getWorld();
            permitted.clear(); // Claims may change while this bounded operation is running.
            for (int checked = 0; checked < 256 && dx <= radius && placed < target; checked++) {
                int ox = dx, oz = dz;
                if (++dz > radius) { dz = -radius; dx++; }
                if (ox * ox + oz * oz > radius * radius || java.util.concurrent.ThreadLocalRandom.current().nextDouble() > 0.85) continue;
                int x = center.getBlockX() + ox, z = center.getBlockZ() + oz, cx = x >> 4, cz = z >> 4;
                if (!w.isChunkLoaded(cx, cz)) continue;
                long key = ((long) cx << 32) ^ (cz & 0xffffffffL);
                if (!permitted.computeIfAbsent(key, ignored -> WormHabitat.unclaimed(w, cx * 16, cz * 16, cx * 16 + 15, cz * 16 + 15))) continue;
                Block block = w.getHighestBlockAt(x, z);
                if (!w.getWorldBorder().isInside(block.getLocation())) continue;
                if (block.getType() == Material.SAND || block.getType() == Material.RED_SAND) {
                    if (worms.profile() == WormWorldProfile.SALUSA) {
                        block.setType(Material.SUSPICIOUS_GRAVEL);
                        mark(block);
                    } else block.setType(Material.SUSPICIOUS_SAND);
                    placed++;
                }
            }
            if (dx <= radius && placed < target) return;
            cancel(); blooms.remove(this);
            if (placed == 0) return;
            if (worms.profile() == WormWorldProfile.ARRAKIS) plugin.announceWormBloom(center);
            if (fallen) w.strikeLightningEffect(center);
            int makers = releaseMakers(center);
            if (bootstrap && makers == WormLifeCycle.MAKERS_PER_BLOOM) {
                String result = "x=" + center.getBlockX() + ",z=" + center.getBlockZ() + ",deposits=" + placed + ",sandtrout=" + makers;
                w.getPersistentDataContainer().set(BOOTSTRAP, PersistentDataType.STRING, result);
                plugin.getLogger().info("Salusa native Light Spice cycle initialized: " + result);
            }
            String message = (fallen ? "Shai-Hulud has fallen" : "A spice bloom has risen") + " at X " + center.getBlockX() + ", Z " + center.getBlockZ()
                + ": " + placed + " spice deposits and " + makers + " sandtrout.";
            for (Player p : w.getPlayers()) p.sendMessage(ChatColor.GOLD + message);
        }
    }

    /** Blooms also rise on their own, not only where a worm has fallen. */
    @EventHandler public void naturalBloom(ChunkPopulateEvent event) {
        World w = event.getWorld();
        int cx = event.getChunk().getX(), cz = event.getChunk().getZ();
        if (!worms.profile().contains(w) || !WormBloomPlacement.candidate(w.getSeed(), cx, cz)) return;
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!w.isChunkLoaded(cx, cz)) return;
            NamespacedKey done = new NamespacedKey(plugin, "natural_bloom_processed");
            var pdc = w.getChunkAt(cx, cz).getPersistentDataContainer();
            if (pdc.has(done)) return;
            pdc.set(done, PersistentDataType.BYTE, (byte) 1);
            int x = cx * 16 + 8, z = cz * 16 + 8;
            Block ground = w.getHighestBlockAt(x, z);
            if (ground.getType() == Material.SAND || ground.getType() == Material.RED_SAND)
                startNaturalBloom(ground.getLocation().add(0.5, 1, 0.5));
        });
    }

    // ---- warden-style vibration summon --------------------------------------------------------------------------

    @EventHandler(ignoreCancelled = true) public void onVibration(GenericGameEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        int weight = WormLifeCycle.weight(event.getEvent().getKey().getKey());
        if (weight > 0) {
            var shield = player.getInventory().getItemInOffHand();
            boolean powered = player.getWorld().getName().equals("arrakis")
                && shield.getType() == Material.ECHO_SHARD && shield.hasItemMeta()
                && shield.getItemMeta().getPersistentDataContainer().getOrDefault(
                    SHIELD_HITS, org.bukkit.persistence.PersistentDataType.INTEGER, 0) > 0;
            feel(player, powered ? weight * 6 : weight, powered);
        }
    }

    /** A note block played on the sand acts as a thumper. */
    @EventHandler(ignoreCancelled = true) public void onThump(NotePlayEvent event) {
        Block b = event.getBlock();
        if (!worms.profile().contains(b.getWorld()) || !sand(b.getRelative(0, -1, 0))) return;
        for (Player p : b.getWorld().getPlayers())
            if (p.getLocation().distanceSquared(b.getLocation()) <= 100) feel(p, WormLifeCycle.weight("note_block_play"));
    }

    private static final org.bukkit.NamespacedKey SHIELD_HITS = new org.bukkit.NamespacedKey("dunetekkit", "shield_hits");

    private void feel(Player player, int weight) { feel(player, weight, false); }

    private void feel(Player player, int weight, boolean poweredShield) {
        if (immuneToSummoning(player)) {
            meters.remove(player.getUniqueId());
            return;
        }
        var cfg = plugin.getConfig();
        if (!lifecycleEnabled() || !cfg.getBoolean(worms.profile() == WormWorldProfile.SALUSA ? "salusa.vibration-enabled" : "sandworms.vibration.enabled", true)) return;
        if (!worms.profile().contains(player.getWorld()) || (!poweredShield && player.isSneaking())
            || (player.getGameMode() != GameMode.SURVIVAL && player.getGameMode() != GameMode.ADVENTURE)) return;
        // Only open sand carries the rhythm; rock and sneaking (which makes no vibration) keep a player safe.
        if (!sand(player.getLocation().clone().subtract(0, 0.5, 0).getBlock())) return;
        if (!WormLifeCycle.heard("Fremen".equalsIgnoreCase(plugin.factionOf(player)), cfg.getDouble("sandworms.vibration.fremen-chance", 0.0005),
            java.util.concurrent.ThreadLocalRandom.current().nextDouble())) return;
        var meter = meters.computeIfAbsent(player.getUniqueId(), id -> new WormLifeCycle.VibrationMeter());
        double threshold = Math.max(10, cfg.getDouble("sandworms.vibration.threshold", 120));
        double score = meter.add(System.currentTimeMillis(), weight, cfg.getDouble("sandworms.vibration.decay-per-second", 2));
        if (score >= threshold / 2) worms.attract(player, cfg.getDouble("sandworms.vibration.range", 64));
        long now = System.currentTimeMillis();
        if (score < threshold || summoning.contains(player.getUniqueId()) || cooldown.getOrDefault(player.getUniqueId(), 0L) > now) return;
        boolean nearby = player.getWorld().getNearbyEntities(player.getLocation(), 80, 48, 80).stream().anyMatch(worms::isWorm);
        if (nearby) return;
        meter.reset();
        cooldown.put(player.getUniqueId(), now + Math.max(30, cfg.getLong("sandworms.vibration.cooldown-seconds", 600)) * 1000L);
        summon(player);
    }

    private static boolean immuneToSummoning(Player player) {
        return player.getWorld().getName().equals("arrakis") && GodwormEquipment.wearing(player);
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
        delayed.put(id, Bukkit.getScheduler().runTaskLater(plugin, () -> {
            delayed.remove(id);
            if (!summoning.remove(id)) return;
            if (!player.isOnline() || !player.getWorld().equals(w) || immuneToSummoning(player)) return;
            Random rng = java.util.concurrent.ThreadLocalRandom.current();
            for (int attempt = 0; attempt < 12; attempt++) {
                double angle = rng.nextDouble() * Math.PI * 2;
                int dist = 24 + rng.nextInt(17);
                int x = player.getLocation().getBlockX() + (int) (Math.cos(angle) * dist), z = player.getLocation().getBlockZ() + (int) (Math.sin(angle) * dist);
                if (!w.isChunkLoaded(x >> 4, z >> 4)) continue;
                if (!WormHabitat.unclaimed(w, x - 2, z - 2, x + 2, z + 2)) continue;
                int y = w.getHighestBlockYAt(x, z);
                Material m = w.getBlockAt(x, y, z).getType();
                if (m != Material.SAND && m != Material.RED_SAND) continue;
                spawnWorm(new Location(w, x + 0.5, y + 1, z + 0.5), player, 0L);
                return;
            }
        }, 60L));
    }
}
