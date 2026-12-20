package com.example.dunerealms;

import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.entity.*;
import org.bukkit.persistence.PersistentDataType;
import java.util.*;

/**
 * A damageable Sniffer body following an invisible Husk with native zombie AI.
 * With {@code sandworms.model: display} (default) the Sniffer is invisible and a block-display worm
 * ({@link SandwormModel}) follows the brain instead, so players need no resource pack.
 */
final class SandwormMobs implements Listener, AutoCloseable {
    private final DuneCore plugin;
    private final WormWorldProfile profile;
    WormWorldProfile profile() { return profile; }
    private final NamespacedKey wormKey, bodyKey, brainKey, modelKey;
    private final Map<UUID, UUID> pairs = new HashMap<>(); // body -> brain
    private final Map<UUID, SandwormModel> models = new HashMap<>(); // body -> visible model
    private final List<SandwormModel> fading = new ArrayList<>(); // models sinking after their worm ended
    private final Map<UUID,WormHitboxes> hitboxes=new HashMap<>();
    private final WormTransport transport;
    private final NamespacedKey birthKey;
    private int ticks;

    SandwormMobs(DuneCore plugin, NamespacedKey wormKey) {
        this(plugin, wormKey, WormWorldProfile.ARRAKIS);
    }

    SandwormMobs(DuneCore plugin, NamespacedKey wormKey, WormWorldProfile profile) {
        this.profile = profile;
        this.plugin = plugin;
        this.wormKey = wormKey;
        bodyKey = new NamespacedKey(plugin, "sandworm_body");
        brainKey = new NamespacedKey(plugin, "sandworm_brain");
        modelKey = new NamespacedKey(plugin, "sandworm_model");
        birthKey = new NamespacedKey(plugin, "sandworm_birth");
        Bukkit.getPluginManager().registerEvents(this, plugin);
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
        World world = profile.world();
        if (world != null) for (Entity entity : new ArrayList<>(world.getEntities())) {
            // Model parts are never saved, but a plugin reload can leave some behind; restored pairs get a fresh model.
            if (entity.getPersistentDataContainer().has(modelKey, PersistentDataType.BYTE)||entity.getPersistentDataContainer().has(WormHitboxes.TARGET,PersistentDataType.STRING)) entity.remove();
            else restore(entity);
        }
        transport=new WormTransport(plugin,wormKey,modelKey,this::retire,profile);
    }

    @Override public void close() {
        transport.close();hitboxes.values().forEach(WormHitboxes::close);hitboxes.clear();
        models.values().forEach(SandwormModel::removeNow);
        fading.forEach(SandwormModel::removeNow);
        models.clear(); fading.clear();
        for (UUID id : pairs.keySet()) {
            Entity entity = Bukkit.getEntity(id);
            if (entity instanceof Sniffer body) body.setInvisible(false);
        }
        pairs.clear();
    }

    private boolean displayModel() {
        return "display".equalsIgnoreCase(plugin.getConfig().getString(profile == WormWorldProfile.SALUSA ? "salusa.worm-model" : "sandworms.model", "display"));
    }

    /** Attaches the block-display model; if it cannot be built (or the sniffer model is configured) the Sniffer stays visible. */
    private void attachModel(Sniffer body, Husk brain) {
        if (models.containsKey(body.getUniqueId())) return;
        if (!displayModel()) { body.setInvisible(false); return; }
        Location at = brain.getLocation();
        if (at == null || at.getWorld() == null) return;
        LivingEntity target = brain.getTarget();
        Location away = target != null ? target.getLocation() : at.clone().add(at.getDirection());
        try {
            double size=sizeOf(body);SandwormModel model=new SandwormModel(at, away, modelKey,size);models.put(body.getUniqueId(),model);hitboxes.put(body.getUniqueId(),new WormHitboxes(plugin,body,model,size));
            body.setInvisible(true);
        } catch (RuntimeException ex) {
            body.setInvisible(false);
        }
    }

    /** The worm ended: its model sinks into the sand and is removed. */
    private void fadeModel(UUID bodyId) {
        WormHitboxes boxes=hitboxes.remove(bodyId);if(boxes!=null)boxes.close();
        SandwormModel model = models.remove(bodyId);
        if (model != null) { model.sink(); fading.add(model); }
    }

    Sniffer spawn(Location location, Player target) { return spawn(location, target, 0L); }

    /** Spawns a worm born at {@code birthMillis} (0 = a grown adult); its size, health and model follow its age. */
    Sniffer spawn(Location location, Player target, long birthMillis) {
        if (!profile.contains(location.getWorld())
            || !location.getWorld().isChunkLoaded(location.getBlockX() >> 4, location.getBlockZ() >> 4)) return null;
        long now = System.currentTimeMillis();
        long birth = birthMillis > 0 ? birthMillis : now - WormLifeCycle.adultAge(timing());
        double size = Math.max(WormLifeCycle.MIN_SIZE, WormLifeCycle.size(timing(), now - birth));
        Husk brain = spawnBrain(location, target, WormLifeCycle.damageFactor(size));
        if (brain == null || !brain.isValid() || brain.isDead()) return null;
        Sniffer body = null;
        try {
            body = spawnBody(location, -1.0, birth);
            if (body == null || !body.isValid() || body.isDead()) { brain.remove(); return null; }
            link(body, brain);
            refreshName(body);
            return body;
        } catch (RuntimeException ex) { if (body != null) { pairs.remove(body.getUniqueId()); fadeModel(body.getUniqueId()); body.remove(); } brain.remove(); throw ex; }
    }

    boolean isWorm(Entity entity) {
        return profile.contains(entity.getWorld()) && entity.getPersistentDataContainer().has(wormKey, PersistentDataType.BYTE);
    }

    int count() {
        World world = profile.world();
        if (world == null) return 0;
        return (int) world.getEntitiesByClass(Sniffer.class).stream().filter(e -> e.isValid() && !e.isDead()
            && e.getPersistentDataContainer().has(wormKey, PersistentDataType.BYTE)).count();
    }

    void retire(UUID id) {
        Entity entity = Bukkit.getEntity(id);
        if (!(entity instanceof Sniffer body) || !body.getPersistentDataContainer().has(wormKey, PersistentDataType.BYTE)) return;
        UUID brainId = id(body, brainKey);
        Entity linked = brainId == null ? null : Bukkit.getEntity(brainId);
        if (linked instanceof Husk brain && body.getUniqueId().equals(id(brain, bodyKey))) brain.remove();
        pairs.remove(id); fadeModel(id); body.remove();
    }

    private Husk spawnBrain(Location location, Player target, double damageFactor) {
        return location.getWorld().spawn(location, Husk.class, brain -> {
            brain.setAdult(); brain.setInvisible(true); brain.setSilent(true);
            brain.setCanPickupItems(false); brain.setRemoveWhenFarAway(true);
            brain.setCollidable(false); brain.getEquipment().clear();
            brain.getPersistentDataContainer().set(bodyKey, PersistentDataType.STRING, "pending");
            brain.getAttribute(Attribute.MAX_HEALTH).setBaseValue(500.0); brain.setHealth(500.0);
            brain.getAttribute(Attribute.ATTACK_DAMAGE).setBaseValue(plugin.getConfig().getDouble("sandworms.attack-damage", 8.0) * damageFactor);
            brain.getAttribute(Attribute.MOVEMENT_SPEED).setBaseValue(plugin.getConfig().getDouble("sandworms.movement-speed", 0.33));
            if (target != null) brain.setTarget(target);
        });
    }

    private Sniffer spawnBody(Location location, double health) { return spawnBody(location, health, 0L); }

    private Sniffer spawnBody(Location location, double health, long birthMillis) {
        long birth = birthMillis > 0 ? birthMillis : System.currentTimeMillis() - WormLifeCycle.adultAge(timing());
        double size = Math.max(WormLifeCycle.MIN_SIZE, WormLifeCycle.size(timing(), System.currentTimeMillis() - birth));
        double maxHealth = plugin.getConfig().getDouble("sandworms.health", 500.0) * WormLifeCycle.healthFactor(size);
        return location.getWorld().spawn(location, Sniffer.class, body -> {
            body.getPersistentDataContainer().set(wormKey, PersistentDataType.BYTE, (byte)1);
            body.getPersistentDataContainer().set(birthKey, PersistentDataType.LONG, birth);
            body.setAdult(); body.setAI(false); body.setGravity(false); body.setCollidable(false);
            body.setSilent(true); body.setRemoveWhenFarAway(false);
            body.setCustomName(ChatColor.GOLD + "Shai-Hulud | Sandworm"); body.setCustomNameVisible(true);
            body.getAttribute(Attribute.MAX_HEALTH).setBaseValue(maxHealth);
            body.setHealth(health < 0 ? maxHealth : Math.max(1.0, Math.min(health, body.getAttribute(Attribute.MAX_HEALTH).getValue())));
            body.getAttribute(Attribute.SCALE).setBaseValue(plugin.getConfig().getDouble("sandworms.scale", 3.5) * size);
        });
    }

    private void link(Sniffer body, Husk brain) {
        if (body == null || brain == null || !body.isValid() || !brain.isValid()) return;
        body.getPersistentDataContainer().set(brainKey, PersistentDataType.STRING, brain.getUniqueId().toString());
        brain.getPersistentDataContainer().set(bodyKey, PersistentDataType.STRING, body.getUniqueId().toString());
        WormStride.wild(brain, plugin);
        pairs.put(body.getUniqueId(), brain.getUniqueId());
        attachModel(body, brain);
    }

    private UUID id(Entity entity, NamespacedKey key) {
        String text = entity.getPersistentDataContainer().get(key, PersistentDataType.STRING);
        try { return text == null ? null : UUID.fromString(text); }
        catch (IllegalArgumentException ex) { return null; }
    }

    @EventHandler public void onLoad(com.destroystokyo.paper.event.entity.EntityAddToWorldEvent event) {
        Entity entity = event.getEntity();
        if (!entity.getPersistentDataContainer().has(wormKey, PersistentDataType.BYTE)
            && !entity.getPersistentDataContainer().has(bodyKey, PersistentDataType.STRING)) return;
        // Both saved entities may load in different order. Wait before repairing a pair.
        Bukkit.getScheduler().runTaskLater(plugin, () -> { if (entity.isValid()) restore(entity); }, 20L);
    }

    private void restore(Entity entity) {
        if (!profile.contains(entity.getWorld())) return;
        if (entity instanceof Husk legacy && legacy.getPersistentDataContainer().has(wormKey, PersistentDataType.BYTE)) {
            // Upgrade existing 1.0.4 sandworms without healing them or generating death rewards.
            Sniffer body = spawnBody(legacy.getLocation(), legacy.getHealth());
            legacy.getPersistentDataContainer().remove(wormKey);
            legacy.setInvisible(true); legacy.setSilent(true); legacy.setCollidable(false);
            legacy.setCustomNameVisible(false); legacy.getEquipment().clear();
            legacy.getAttribute(Attribute.SCALE).setBaseValue(1.0);
            link(body, legacy);
        } else if (entity instanceof Sniffer body && body.getPersistentDataContainer().has(wormKey, PersistentDataType.BYTE)) {
            UUID brainId = id(body, brainKey);
            Entity candidate = brainId == null ? null : Bukkit.getEntity(brainId);
            if (candidate instanceof Husk brain && body.getUniqueId().equals(id(brain, bodyKey))) link(body, brain);
            else if (brainId == null || body.getTicksLived() >= 20) link(body, spawnBrain(body.getLocation(), null, 1.0));
        } else if (entity instanceof Husk brain && brain.getPersistentDataContainer().has(bodyKey, PersistentDataType.STRING)) {
            UUID bodyId = id(brain, bodyKey);
            Entity candidate = bodyId == null ? null : Bukkit.getEntity(bodyId);
            if (candidate instanceof Sniffer body && brain.getUniqueId().equals(id(body, brainKey))) link(body, brain);
            else if (brain.getTicksLived() >= 20) brain.remove();
        }
    }

    WormLifeCycle.Timing timing() {
        var c = plugin.getConfig();
        try {
            return WormLifeCycle.Timing.ofHours(c.getDouble("sandworms.life.sandtrout-hours", 1), c.getDouble("sandworms.life.little-maker-hours", 6),
                c.getDouble("sandworms.life.growth-days", 14), c.getDouble("sandworms.life.lifespan-days", 60));
        } catch (IllegalArgumentException ex) { return WormLifeCycle.Timing.defaults(); }
    }

    long ageOf(Entity body) {
        Long birth = body.getPersistentDataContainer().get(birthKey, PersistentDataType.LONG);
        if (birth == null) {
            birth = System.currentTimeMillis() - WormLifeCycle.adultAge(timing());
            body.getPersistentDataContainer().set(birthKey, PersistentDataType.LONG, birth);
        }
        return Math.max(0L, System.currentTimeMillis() - birth);
    }

    double sizeOf(Entity body) {
        double size = WormLifeCycle.size(timing(), ageOf(body));
        return size <= 0 ? 1.0 : size;
    }

    /** Re-evaluates every worm's age: rebuilds the model when its size step changes, and ends worms that outlive their lifespan. */
    private void growAll() {
        for (var entry : new ArrayList<>(pairs.entrySet())) {
            if (!(Bukkit.getEntity(entry.getKey()) instanceof Sniffer body) || !body.isValid() || body.isDead()) continue;
            if (!(Bukkit.getEntity(entry.getValue()) instanceof Husk brain) || !brain.isValid()) continue;
            var stage = WormLifeCycle.stage(timing(), ageOf(body));
            if (stage == WormLifeCycle.Stage.EXPIRED) { body.setHealth(0.0); continue; }
            double size = sizeOf(body);
            applyStats(body, brain);
            SandwormModel model = models.get(body.getUniqueId());
            double expectedMax = plugin.getConfig().getDouble("sandworms.health", 500.0) * WormLifeCycle.healthFactor(size);
            if ((model == null || Math.abs(model.size() - size) < 1e-9)
                && Math.abs(body.getAttribute(Attribute.MAX_HEALTH).getBaseValue() - expectedMax) < 1e-9) continue;
            double ratio = body.getHealth() / body.getAttribute(Attribute.MAX_HEALTH).getValue();
            WormHitboxes oldBoxes = hitboxes.remove(body.getUniqueId());
            if (oldBoxes != null) oldBoxes.close();
            if (model != null) model.removeNow(); models.remove(body.getUniqueId());
            double max = expectedMax;
            body.getAttribute(Attribute.MAX_HEALTH).setBaseValue(max);
            body.setHealth(Math.max(1.0, Math.min(max, max * ratio)));
            body.getAttribute(Attribute.SCALE).setBaseValue(plugin.getConfig().getDouble("sandworms.scale", 3.5) * size);
            attachModel(body, brain);
        }
    }

    /** Turns a wild worm into a tamed, rideable one owned by {@code owner} (same as the contaminated spice block). */
    boolean tame(Sniffer body, UUID owner) { return transport.convert(body, owner) != null; }

    /** Sends worms within {@code range} blocks toward a thumper; returns how many are coming. */
    int lure(Location source, double range) {
        int coming = 0;
        for (UUID brainId : new ArrayList<>(pairs.values())) {
            if (!(Bukkit.getEntity(brainId) instanceof Husk brain) || !brain.isValid() || brain.getWorld() != source.getWorld()) continue;
            if (brain.getLocation().distanceSquared(source) > range * range) continue;
            brain.setTarget(null);
            brain.getPathfinder().moveTo(source, 1.0);
            coming++;
        }
        return coming;
    }

    /** Distance from {@code source} to the nearest worm head on its world, or infinity. */
    double nearestWorm(Location source) {
        double best = Double.POSITIVE_INFINITY;
        for (UUID brainId : pairs.values())
            if (Bukkit.getEntity(brainId) instanceof Husk brain && brain.isValid() && brain.getWorld() == source.getWorld())
                best = Math.min(best, brain.getLocation().distance(source));
        return best;
    }

    /** Makes the nearest worms within {@code range} surface (e.g. to swallow a thumper). */
    void surfaceNear(Location source, double range) {
        for (UUID bodyId : pairs.keySet()) {
            SandwormModel model = models.get(bodyId);
            if (model != null && Bukkit.getEntity(pairs.get(bodyId)) instanceof Husk brain && brain.getWorld() == source.getWorld()
                && brain.getLocation().distanceSquared(source) <= range * range) model.surfaceFor(80);
        }
    }

    /** A vibration was felt: worms on Arrakis within {@code range} turn toward the source. */
    int attract(Player source, double range) {
        int turned = 0;
        for (UUID brainId : new ArrayList<>(pairs.values())) {
            if (!(Bukkit.getEntity(brainId) instanceof Husk brain) || !brain.isValid() || brain.getWorld() != source.getWorld()) continue;
            if (brain.getLocation().distanceSquared(source.getLocation()) > range * range) continue;
            if (!(brain.getTarget() instanceof Player)) { brain.setTarget(source); turned++; }
        }
        return turned;
    }

    /** Age-scaled attack damage on the brain and a name plate with the worm's stage and a health bar. */
    private void applyStats(Sniffer body, Husk brain) {
        var damage = brain.getAttribute(Attribute.ATTACK_DAMAGE);
        if (damage != null) damage.setBaseValue(plugin.getConfig().getDouble("sandworms.attack-damage", 8.0) * WormLifeCycle.damageFactor(sizeOf(body)));
        refreshName(body);
    }

    private void refreshName(Sniffer body) {
        var stage = WormLifeCycle.stage(timing(), ageOf(body));
        @SuppressWarnings("deprecation") double max = body.getMaxHealth();
        String title = switch (stage) { case JUVENILE -> "Young Worm"; case ANCIENT -> "Ancient Worm"; default -> "Sandworm"; };
        String bar = WormLifeCycle.healthBar(body.getHealth(), max, 20);
        body.setCustomName(ChatColor.GOLD + "Shai-Hulud | " + title + ChatColor.GRAY + " [" + ChatColor.RED + bar + ChatColor.GRAY + "] "
            + ChatColor.WHITE + (int) Math.ceil(body.getHealth()) + "/" + (int) max);
        body.setCustomNameVisible(true);
    }

    private void tick() {
        if (++ticks % 200 == 0) growAll();
        if (ticks % 10 == 0) for (UUID id : pairs.keySet()) if (Bukkit.getEntity(id) instanceof Sniffer worm && worm.isValid()) refreshName(worm);
        transport.tick();fading.removeIf(model -> !model.tick(null));
        for (var entry : new ArrayList<>(pairs.entrySet())) {
            Entity bodyEntity = Bukkit.getEntity(entry.getKey()), brainEntity = Bukkit.getEntity(entry.getValue());
            if (!(bodyEntity instanceof Sniffer body)) {
                if (brainEntity != null && brainEntity.isValid()) brainEntity.remove();
                pairs.remove(entry.getKey()); fadeModel(entry.getKey()); continue;
            }
            if (!(brainEntity instanceof Husk brain)) {
                // On despawn remove the visual; chunk unload is handled by the delayed load repair.
                if (body.isValid()) body.remove();
                pairs.remove(entry.getKey()); fadeModel(entry.getKey()); continue;
            }
            if (!body.isValid() || body.isDead() || !brain.isValid() || brain.isDead()) continue;
            if (!profile.contains(brain.getWorld())) {
                brain.remove(); body.remove(); pairs.remove(entry.getKey()); fadeModel(entry.getKey()); continue;
            }
            body.teleport(brain.getLocation());
            body.setRotation(brain.getLocation().getYaw(), 0);
            SandwormModel model = models.get(entry.getKey());
            if (model != null) {
                // Travel beneath the dunes; erupt to strike when a target is close (or after being hit).
                var target = brain.getTarget();
                boolean striking = target != null && target.getWorld() == brain.getWorld() && target.getLocation().distanceSquared(brain.getLocation()) <= 12 * 12;
                if (striking) model.surfaceFor(60);
                model.burrow(plugin.getConfig().getDouble("sandworms.burrow-depth", 0.85));
                model.tick(brain.getLocation());
            }
            WormHitboxes boxes=hitboxes.get(entry.getKey());if(boxes!=null)boxes.tick();
        }
    }

    /** Hits on the Sniffer body flash the visible model red. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true) public void onBodyDamage(EntityDamageEvent event) {
        SandwormModel model = models.get(event.getEntity().getUniqueId());
        if (model != null) { model.flash(); model.surfaceFor(100); }
    }

    @EventHandler(priority = EventPriority.HIGHEST) public void onBrainDamage(EntityDamageEvent event) {
        if (event.getEntity().getPersistentDataContainer().has(bodyKey, PersistentDataType.STRING)) event.setCancelled(true);
    }

    @EventHandler public void onBrainCombust(EntityCombustEvent event) {
        if (event.getEntity().getPersistentDataContainer().has(bodyKey, PersistentDataType.STRING)) event.setCancelled(true);
    }

    @EventHandler public void onBrainTarget(EntityTargetLivingEntityEvent event) {
        if (!event.getEntity().getPersistentDataContainer().has(bodyKey, PersistentDataType.STRING)) return;
        if (event.getTarget() != null && (!(event.getTarget() instanceof Player)
            || !profile.contains(event.getTarget().getWorld()))) event.setCancelled(true);
    }

    @EventHandler public void onDeath(EntityDeathEvent event) {
        Entity entity = event.getEntity();
        UUID partner = entity instanceof Sniffer ? id(entity, brainKey) : id(entity, bodyKey);
        if (partner == null) return;
        event.getDrops().clear(); event.setDroppedExp(0);
        Entity other = Bukkit.getEntity(partner);
        if (other != null) other.remove();
        UUID bodyId = entity instanceof Sniffer ? entity.getUniqueId() : partner;
        pairs.remove(bodyId);
        fadeModel(bodyId);
    }
}
