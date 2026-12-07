package com.example.dunerealms;

import java.io.File;
import java.io.IOException;
import java.util.*;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.Block;
import org.bukkit.block.Container;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.*;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.event.*;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Spice harvesters and refineries. A harvester is a Sniffer-sized crawler (an invisible Sniffer under block-display
 * armour) that walks to a marked area, breaks suspicious-sand deposits, and returns home when full. Home is a
 * refinery (Fremen and House) or a container (Sardaukar on Salusa Secundus). Noise from machines can call worms.
 */
final class Machines implements Listener, AutoCloseable {
    private static final int IDLE = 0, GO = 1, MINE = 2, RETURN = 3;

    private final DuneCore plugin;
    private final SandwormMobs worms;
    private final NamespacedKey typeKey, rawKey, stateKey, areaKey, homeKey, ownerKey, wearKey, itemKey, skinKey;
    private final Map<UUID, Runtime> runtimes = new HashMap<>();
    private final Map<String, Refinery> refineries = new HashMap<>();
    private final Map<UUID, Location> areaMark = new HashMap<>(), homeMark = new HashMap<>();
    private final List<org.bukkit.scheduler.BukkitTask> tasks = new ArrayList<>();
    private final List<NamespacedKey> recipes = new ArrayList<>();
    private final File file;
    private boolean dirty;
    private long tickNo;

    private static final class Runtime {
        final MachineRules.HourlyCap cap = new MachineRules.HourlyCap();
        Skin skin; Block target; long nextDeposit; int searchCooldown;
    }
    private static final class Refinery {
        final Location anchor; final MachineRules.Type type; final UUID owner; final int turns; final MachineRules.RefineryState state = new MachineRules.RefineryState();
        Refinery(Location anchor, MachineRules.Type type, UUID owner, int turns) { this.anchor = anchor; this.type = type; this.owner = owner; this.turns = turns; }
    }

    Machines(DuneCore plugin, SandwormMobs worms) {
        this.plugin = plugin; this.worms = worms;
        typeKey = new NamespacedKey(plugin, "harvester_type"); rawKey = new NamespacedKey(plugin, "harvester_raw");
        stateKey = new NamespacedKey(plugin, "harvester_state"); areaKey = new NamespacedKey(plugin, "harvester_area");
        homeKey = new NamespacedKey(plugin, "harvester_home"); ownerKey = new NamespacedKey(plugin, "harvester_owner");
        wearKey = new NamespacedKey(plugin, "harvester_wear"); itemKey = new NamespacedKey(plugin, "machine_item");
        skinKey = new NamespacedKey(plugin, "machine_skin");
        file = new File(plugin.getDataFolder(), "refineries.yml");
        load();
        registerRecipes();
        Bukkit.getPluginManager().registerEvents(this, plugin);
        tasks.add(Bukkit.getScheduler().runTaskTimer(plugin, this::tickHarvesters, 40L, 2L));
        tasks.add(Bukkit.getScheduler().runTaskTimer(plugin, this::tickRefineries, 60L, 20L));
        tasks.add(Bukkit.getScheduler().runTaskTimer(plugin, this::scan, 40L, 100L));
    }

    @Override public void close() {
        HandlerList.unregisterAll(this);
        tasks.forEach(org.bukkit.scheduler.BukkitTask::cancel); tasks.clear();
        runtimes.values().forEach(r -> { if (r.skin != null) r.skin.remove(); }); runtimes.clear();
        recipes.forEach(Bukkit::removeRecipe); recipes.clear();
        save();
    }

    // ---- items ----------------------------------------------------------------------------------------------------

    ItemStack harvesterItem(MachineRules.Type type) { return tagged(Material.CHEST_MINECART, ChatColor.GOLD + type.label() + " Harvester", "harvester:" + type.name().toLowerCase(Locale.ROOT),
        "A crawler the size of a Sniffer. Right-click sand to deploy,", "then point it at deposits with the Harvester Wand."); }
    ItemStack refineryItem(MachineRules.Type type) { return tagged(Material.BLAST_FURNACE, ChatColor.GOLD + type.label() + " Refinery", "refinery:" + type.name().toLowerCase(Locale.ROOT),
        "Place on flat, clear sand: needs a 15 x 30 area.", "Raw spice in, refined spice out."); }
    ItemStack wandItem() { return tagged(Material.BLAZE_ROD, ChatColor.GOLD + "Harvester Wand", "wand",
        "Click sand to mark the mining area, sneak-click to mark home.", "Then click a harvester to send it out."); }

    private ItemStack tagged(Material material, String name, String id, String... lore) {
        ItemStack item = new ItemStack(material); ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(name); meta.setLore(Arrays.stream(lore).map(l -> ChatColor.GRAY + l).toList());
        meta.getPersistentDataContainer().set(itemKey, PersistentDataType.STRING, id);
        item.setItemMeta(meta); return item;
    }
    private String idOf(ItemStack item) {
        return item == null || !item.hasItemMeta() ? "" : item.getItemMeta().getPersistentDataContainer().getOrDefault(itemKey, PersistentDataType.STRING, "");
    }

    private void registerRecipes() {
        add("harvester_fremen", harvesterItem(MachineRules.Type.FREMEN), new String[] {" H ", "CPC", "SSS"},
            Map.of('H', Material.HOPPER, 'C', Material.COPPER_INGOT, 'P', Material.PISTON, 'S', Material.SANDSTONE));
        add("harvester_house", harvesterItem(MachineRules.Type.HOUSE), new String[] {"IHI", "DPD", "BBB"},
            Map.of('I', Material.IRON_INGOT, 'H', Material.HOPPER, 'D', Material.DIAMOND, 'P', Material.PISTON, 'B', Material.IRON_BLOCK));
        add("refinery_fremen", refineryItem(MachineRules.Type.FREMEN), new String[] {"SBS", "CFC", "SSS"},
            Map.of('S', Material.SANDSTONE, 'B', Material.CAULDRON, 'C', Material.COPPER_INGOT, 'F', Material.BLAST_FURNACE));
        add("refinery_house", refineryItem(MachineRules.Type.HOUSE), new String[] {"III", "DFD", "BBB"},
            Map.of('I', Material.IRON_INGOT, 'D', Material.DIAMOND, 'F', Material.BLAST_FURNACE, 'B', Material.IRON_BLOCK));
        add("harvester_wand", wandItem(), new String[] {" C ", " S ", " S "}, Map.of('C', Material.COMPASS, 'S', Material.STICK));
    }
    private void add(String name, ItemStack result, String[] shape, Map<Character, Material> ingredients) {
        NamespacedKey key = new NamespacedKey(plugin, name);
        Bukkit.removeRecipe(key);
        ShapedRecipe recipe = new ShapedRecipe(key, result); recipe.shape(shape);
        ingredients.forEach(recipe::setIngredient);
        Bukkit.addRecipe(recipe); recipes.add(key);
    }

    // ---- placing, marking, interacting -----------------------------------------------------------------------------

    private String arrakis() { return plugin.getConfig().getString("harvester.arrakis-world", "arrakis"); }
    private String salusa() { return plugin.getConfig().getString("harvester.salusa-world", "salusa_secundus"); }
    private boolean lightWorld(String world) { return world.equalsIgnoreCase(salusa()); }
    private static MachineRules.Type typeOfItem(String id) { int i = id.indexOf(':'); return i < 0 ? null : MachineRules.Type.parse(id.substring(i + 1)); }

    @EventHandler public void onUse(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        Player p = event.getPlayer(); Block clicked = event.getClickedBlock();
        String id = idOf(event.getItem());
        if (event.getAction() == Action.RIGHT_CLICK_BLOCK && clicked != null) {
            Refinery refinery = refineries.get(key(clicked.getLocation()));
            if (refinery != null && !id.startsWith("refinery:")) { event.setCancelled(true); useRefinery(p, refinery, event.getItem()); return; }
            if (id.equals("wand")) {
                event.setCancelled(true);
                if (p.isSneaking()) { homeMark.put(p.getUniqueId(), clicked.getLocation().add(0.5, 1, 0.5)); p.sendMessage(ChatColor.GOLD + "Home marked."); }
                else { areaMark.put(p.getUniqueId(), clicked.getLocation().add(0.5, 1, 0.5)); p.sendMessage(ChatColor.GOLD + "Mining area marked (radius " + radius() + ")."); }
                return;
            }
            if (id.startsWith("harvester:")) { event.setCancelled(true); deploy(p, clicked, id, event.getItem()); }
        }
    }

    private int radius() { return plugin.getConfig().getInt("harvester.area-radius", 12); }

    private void deploy(Player p, Block ground, String id, ItemStack item) {
        MachineRules.Type type = typeOfItem(id);
        if (type == null) return;
        World w = ground.getWorld();
        if (!MachineRules.allowedIn(type, w.getName(), arrakis(), salusa())) {
            p.sendMessage(ChatColor.RED + (type == MachineRules.Type.SARDAUKAR ? "Sardaukar harvesters work only on Salusa Secundus." : "This harvester works only on Arrakis.")); return;
        }
        Location at = ground.getLocation().add(0.5, 1, 0.5);
        Sniffer host = w.spawn(at, Sniffer.class, s -> {
            s.setAI(false); s.setGravity(false); s.setInvisible(true); s.setSilent(true); s.setPersistent(true); s.setRemoveWhenFarAway(false);
            var hp = s.getAttribute(Attribute.MAX_HEALTH); if (hp != null) hp.setBaseValue(60);
            s.setHealth(60);
            PersistentDataContainer pdc = s.getPersistentDataContainer();
            pdc.set(typeKey, PersistentDataType.STRING, type.name()); pdc.set(rawKey, PersistentDataType.INTEGER, 0);
            pdc.set(stateKey, PersistentDataType.INTEGER, IDLE); pdc.set(ownerKey, PersistentDataType.STRING, p.getUniqueId().toString());
            pdc.set(wearKey, PersistentDataType.INTEGER, 0); pdc.set(homeKey, PersistentDataType.STRING, code(at));
        });
        if (host == null) return;
        if (p.getGameMode() != GameMode.CREATIVE) item.setAmount(item.getAmount() - 1);
        p.sendMessage(ChatColor.GOLD + type.label() + " harvester deployed. Mark an area with the Harvester Wand, then click the harvester with it.");
    }

    @EventHandler public void onHarvesterClick(PlayerInteractEntityEvent event) {
        if (!(event.getRightClicked() instanceof Sniffer host) || !host.getPersistentDataContainer().has(typeKey, PersistentDataType.STRING)) return;
        event.setCancelled(true);
        if (event.getHand() != EquipmentSlot.HAND) return;
        Player p = event.getPlayer(); PersistentDataContainer pdc = host.getPersistentDataContainer();
        MachineRules.Type type = MachineRules.Type.parse(pdc.get(typeKey, PersistentDataType.STRING));
        if (type == null || !p.getUniqueId().toString().equals(pdc.get(ownerKey, PersistentDataType.STRING))) { p.sendMessage(ChatColor.RED + "This is not your harvester."); return; }
        String held = idOf(p.getInventory().getItemInMainHand());
        if (held.equals("wand")) {
            Location area = areaMark.get(p.getUniqueId());
            if (area == null) { p.sendMessage(ChatColor.RED + "Mark a mining area first (click sand with the wand)."); return; }
            if (!area.getWorld().equals(host.getWorld())) { p.sendMessage(ChatColor.RED + "That area is in another world."); return; }
            pdc.set(areaKey, PersistentDataType.STRING, code(area));
            Location home = homeMark.get(p.getUniqueId());
            if (home != null) pdc.set(homeKey, PersistentDataType.STRING, code(home));
            pdc.set(stateKey, PersistentDataType.INTEGER, GO);
            p.sendMessage(ChatColor.GOLD + "Harvester sent out.");
        } else if (p.isSneaking()) {
            pickUp(host, p);
        } else {
            int state = pdc.getOrDefault(stateKey, PersistentDataType.INTEGER, IDLE);
            MachineRules.Harvester spec = MachineRules.harvester(type, lightWorld(host.getWorld().getName()));
            p.sendActionBar(net.kyori.adventure.text.Component.text(type.label() + " harvester: " + new String[] {"idle", "heading out", "mining", "returning"}[state]
                + " | load " + pdc.getOrDefault(rawKey, PersistentDataType.INTEGER, 0) + "/" + spec.capacity()
                + " | wear " + pdc.getOrDefault(wearKey, PersistentDataType.INTEGER, 0) + "/" + maxWear(), net.kyori.adventure.text.format.NamedTextColor.GOLD));
        }
    }

    private int maxWear() { return plugin.getConfig().getInt("harvester.max-wear", 600); }

    private void pickUp(Sniffer host, Player p) {
        PersistentDataContainer pdc = host.getPersistentDataContainer();
        MachineRules.Type type = MachineRules.Type.parse(pdc.get(typeKey, PersistentDataType.STRING));
        int raw = pdc.getOrDefault(rawKey, PersistentDataType.INTEGER, 0);
        Location at = host.getLocation();
        discard(host);
        at.getWorld().dropItemNaturally(at, harvesterItem(type));
        if (raw > 0) at.getWorld().dropItemNaturally(at, produce(at.getWorld().getName(), raw));
        p.sendMessage(ChatColor.GOLD + "Harvester recovered.");
    }

    private void discard(Sniffer host) {
        Runtime r = runtimes.remove(host.getUniqueId());
        if (r != null && r.skin != null) r.skin.remove();
        host.remove();
    }

    @EventHandler public void onHarvesterDeath(EntityDeathEvent event) {
        if (!(event.getEntity() instanceof Sniffer host) || !host.getPersistentDataContainer().has(typeKey, PersistentDataType.STRING)) return;
        event.getDrops().clear(); event.setDroppedExp(0);
        MachineRules.Type type = MachineRules.Type.parse(host.getPersistentDataContainer().get(typeKey, PersistentDataType.STRING));
        Runtime r = runtimes.remove(host.getUniqueId());
        if (r != null && r.skin != null) r.skin.remove();
        if (type != null) host.getWorld().dropItemNaturally(host.getLocation(), harvesterItem(type));
    }

    private ItemStack produce(String world, int amount) {
        return lightWorld(world) ? plugin.coreItem(Material.YELLOW_DYE, "Spice Light", "spice_light", amount) : plugin.melange(amount);
    }

    // ---- harvester behaviour ---------------------------------------------------------------------------------------

    private void scan() {
        for (String name : new String[] {arrakis(), salusa()}) {
            World w = Bukkit.getWorld(name);
            if (w == null) continue;
            for (Sniffer s : w.getEntitiesByClass(Sniffer.class)) {
                if (!s.isValid() || !s.getPersistentDataContainer().has(typeKey, PersistentDataType.STRING)) continue;
                runtimes.computeIfAbsent(s.getUniqueId(), id -> new Runtime());
            }
        }
    }

    private void tickHarvesters() {
        tickNo += 2;
        for (var it = new ArrayList<>(runtimes.entrySet()).iterator(); it.hasNext();) {
            var entry = it.next(); Runtime r = entry.getValue();
            if (!(Bukkit.getEntity(entry.getKey()) instanceof Sniffer host) || !host.isValid()) {
                if (r.skin != null) r.skin.remove();
                runtimes.remove(entry.getKey()); continue;
            }
            try { run(host, r); } catch (RuntimeException ex) { plugin.getLogger().warning("Harvester error: " + ex); }
        }
    }

    private void run(Sniffer host, Runtime r) {
        PersistentDataContainer pdc = host.getPersistentDataContainer();
        MachineRules.Type type = MachineRules.Type.parse(pdc.get(typeKey, PersistentDataType.STRING));
        if (type == null) return;
        World w = host.getWorld();
        if (!MachineRules.allowedIn(type, w.getName(), arrakis(), salusa())) { pdc.set(stateKey, PersistentDataType.INTEGER, IDLE); return; }
        MachineRules.Harvester spec = MachineRules.harvester(type, lightWorld(w.getName()));
        int state = pdc.getOrDefault(stateKey, PersistentDataType.INTEGER, IDLE), raw = pdc.getOrDefault(rawKey, PersistentDataType.INTEGER, 0);
        if (r.skin == null) r.skin = new Skin(host, type, skinKey);
        Location area = decode(w, pdc.get(areaKey, PersistentDataType.STRING)), home = decode(w, pdc.get(homeKey, PersistentDataType.STRING));
        if (tickNo % 100 == 0 && state != IDLE && noise(host, spec)) return;
        switch (state) {
            case GO -> { if (area == null) state = IDLE; else if (step(host, area, spec.speed())) state = MINE; }
            case MINE -> {
                if (area == null) { state = IDLE; break; }
                if (r.target == null || r.target.getType() != Material.SUSPICIOUS_SAND) {
                    r.target = null;
                    if (--r.searchCooldown <= 0) { r.target = nearestDeposit(area); r.searchCooldown = 10; if (r.target == null) { state = RETURN; break; } }
                }
                if (r.target != null) {
                    Location t = r.target.getLocation().add(0.5, 1, 0.5);
                    if (host.getLocation().distanceSquared(t) > 6.25) step(host, t, spec.speed());
                    else if (tickNo >= r.nextDeposit) {
                        if (!r.cap.tryUse(System.currentTimeMillis(), spec.yield(), spec.maxPerHour())) { state = RETURN; break; }
                        r.target.setType(Material.SAND); r.target = null;
                        w.spawnParticle(Particle.BLOCK, host.getLocation().add(0, 0.4, 0), 14, 0.6, 0.2, 0.6, Material.SAND.createBlockData());
                        w.playSound(host.getLocation(), Sound.BLOCK_SAND_BREAK, 1f, 0.7f);
                        raw += spec.yield(); r.nextDeposit = tickNo + spec.intervalTicks();
                        int wear = pdc.getOrDefault(wearKey, PersistentDataType.INTEGER, 0) + 1;
                        pdc.set(wearKey, PersistentDataType.INTEGER, wear);
                        if (wear >= maxWear()) { worn(host, raw, type); return; }
                        if (raw >= spec.capacity()) state = RETURN;
                    }
                }
            }
            case RETURN -> {
                Location target = home == null ? host.getLocation() : home;
                if (step(host, target, spec.speed())) {
                    deliver(host, target, raw);
                    raw = 0; state = plugin.getConfig().getBoolean("harvester.auto-repeat", true) && area != null ? GO : IDLE;
                }
            }
            default -> { }
        }
        pdc.set(stateKey, PersistentDataType.INTEGER, state); pdc.set(rawKey, PersistentDataType.INTEGER, raw);
        r.skin.tick(raw / (double) spec.capacity(), state == MINE);
    }

    private void worn(Sniffer host, int raw, MachineRules.Type type) {
        Location at = host.getLocation();
        if (raw > 0) at.getWorld().dropItemNaturally(at, produce(at.getWorld().getName(), raw));
        at.getWorld().playSound(at, Sound.ENTITY_ITEM_BREAK, 1.2f, 0.6f);
        at.getWorld().spawnParticle(Particle.LARGE_SMOKE, at, 20, 0.5, 0.5, 0.5, 0.02);
        Player owner = Bukkit.getPlayer(UUID.fromString(host.getPersistentDataContainer().get(ownerKey, PersistentDataType.STRING)));
        if (owner != null) owner.sendMessage(ChatColor.RED + "Your " + type.label() + " harvester has worn out.");
        discard(host);
    }

    private Block nearestDeposit(Location center) {
        World w = center.getWorld(); int r = radius(); Block best = null; double bd = Double.MAX_VALUE;
        for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) {
            int bx = center.getBlockX() + x, bz = center.getBlockZ() + z;
            if (!w.isChunkLoaded(bx >> 4, bz >> 4)) continue;
            int top = w.getHighestBlockYAt(bx, bz);
            for (int y = top; y >= top - 2; y--) {
                Block b = w.getBlockAt(bx, y, bz);
                if (b.getType() != Material.SUSPICIOUS_SAND) continue;
                double d = b.getLocation().distanceSquared(center);
                if (d < bd) { bd = d; best = b; }
            }
        }
        return best;
    }

    private boolean step(Sniffer host, Location to, double speed) {
        Location from = host.getLocation();
        double dx = to.getX() - from.getX(), dz = to.getZ() - from.getZ(), d = Math.hypot(dx, dz);
        if (d < 1.5) return true;
        double s = Math.min(speed, d), nx = from.getX() + dx / d * s, nz = from.getZ() + dz / d * s;
        int y = host.getWorld().getHighestBlockYAt((int) Math.floor(nx), (int) Math.floor(nz)) + 1;
        host.teleport(new Location(host.getWorld(), nx, y, nz, (float) Math.toDegrees(Math.atan2(-dx, dz)), 0f));
        return false;
    }

    /** Delivers a load: into a refinery at home, else into a container there, else onto the ground. */
    private void deliver(Sniffer host, Location home, int raw) {
        if (raw <= 0) return;
        World w = home.getWorld(); String world = w.getName();
        if (!lightWorld(world)) {
            for (int dx = -4; dx <= 4; dx++) for (int dz = -4; dz <= 4; dz++) for (int dy = -2; dy <= 2; dy++) {
                Refinery refinery = refineries.get(key(home.clone().add(dx, dy, dz)));
                if (refinery != null) { refinery.state.raw += raw; dirty = true; w.playSound(home, Sound.BLOCK_BARREL_CLOSE, 1f, 0.8f); return; }
            }
        }
        ItemStack stack = produce(world, raw);
        Block below = home.clone().subtract(0, 1, 0).getBlock();
        if (below.getState() instanceof Container c) {
            for (ItemStack rest : c.getInventory().addItem(stack).values()) w.dropItemNaturally(home, rest);
        } else w.dropItemNaturally(home, stack);
    }

    /** Noise from a working machine may draw a worm, or call one. Returns true if the harvester was swallowed. */
    private boolean noise(Sniffer host, MachineRules.Harvester spec) {
        if (!host.getWorld().getName().equalsIgnoreCase(arrakis())) return false;
        double chance = MachineRules.callChance(spec.vibration(), plugin.getConfig().getDouble("machines.worm-attraction", 1.0));
        if (worms.nearestWorm(host.getLocation()) <= 8) {
            worms.surfaceNear(host.getLocation(), 12);
            host.getWorld().playSound(host.getLocation(), Sound.ENTITY_GENERIC_EAT, 2f, 0.3f);
            Player owner = Bukkit.getPlayer(UUID.fromString(host.getPersistentDataContainer().get(ownerKey, PersistentDataType.STRING)));
            if (owner != null) owner.sendMessage(ChatColor.RED + "A worm swallowed your harvester and its load.");
            discard(host); return true;
        }
        if (ThreadLocalRandom().nextDouble() < chance) {
            if (worms.lure(host.getLocation(), plugin.getConfig().getDouble("machines.worm-range", 96)) == 0 && ThreadLocalRandom().nextDouble() < 0.1) callWorm(host.getLocation());
        }
        return false;
    }
    private static java.util.concurrent.ThreadLocalRandom ThreadLocalRandom() { return java.util.concurrent.ThreadLocalRandom.current(); }

    private void callWorm(Location near) {
        World w = near.getWorld();
        for (int attempt = 0; attempt < 10; attempt++) {
            double angle = ThreadLocalRandom().nextDouble() * Math.PI * 2; int dist = 50 + ThreadLocalRandom().nextInt(21);
            int x = near.getBlockX() + (int) (Math.cos(angle) * dist), z = near.getBlockZ() + (int) (Math.sin(angle) * dist);
            if (!w.isChunkLoaded(x >> 4, z >> 4)) continue;
            int y = w.getHighestBlockYAt(x, z); Material m = w.getBlockAt(x, y, z).getType();
            if (m != Material.SAND && m != Material.RED_SAND) continue;
            plugin.spawnSandworm(new Location(w, x + 0.5, y + 1, z + 0.5), null, 0L);
            return;
        }
    }

    // ---- refineries ---------------------------------------------------------------------------------------------------

    private static String key(Location l) { return l.getWorld().getName() + ":" + l.getBlockX() + ":" + l.getBlockY() + ":" + l.getBlockZ(); }
    private static String code(Location l) { return l.getBlockX() + "," + l.getBlockY() + "," + l.getBlockZ(); }
    private static Location decode(World w, String s) {
        if (s == null) return null;
        String[] p = s.split(",");
        try { return new Location(w, Integer.parseInt(p[0]) + 0.5, Integer.parseInt(p[1]), Integer.parseInt(p[2]) + 0.5); } catch (RuntimeException ex) { return null; }
    }

    private int turnsOf(Player p) { float yaw = (p.getLocation().getYaw() % 360 + 360) % 360; return (int) Math.round(yaw / 90.0) % 4; }

    private List<Block> cellBlocks(Location anchor, MachineRules.Type type, int turns, boolean skipAnchor) {
        List<Block> out = new ArrayList<>();
        for (var c : RefineryBlueprint.cells(type)) {
            int[] o = RefineryBlueprint.rotate(c.x(), c.z(), turns);
            if (skipAnchor && c.x() == RefineryBlueprint.ANCHOR_X && c.y() == 0 && c.z() == RefineryBlueprint.ANCHOR_Z) continue;
            out.add(anchor.getWorld().getBlockAt(anchor.getBlockX() + o[0], anchor.getBlockY() + c.y(), anchor.getBlockZ() + o[1]));
        }
        return out;
    }

    @EventHandler(ignoreCancelled = true) public void onPlaceRefinery(BlockPlaceEvent event) {
        String id = idOf(event.getItemInHand());
        if (!id.startsWith("refinery:")) return;
        MachineRules.Type type = typeOfItem(id); Player p = event.getPlayer(); Block anchorBlock = event.getBlockPlaced();
        if (type == null || !MachineRules.allowedIn(type, anchorBlock.getWorld().getName(), arrakis(), salusa())) {
            event.setCancelled(true); p.sendMessage(ChatColor.RED + "A refinery of this kind cannot be built here."); return;
        }
        int turns = turnsOf(p); Location anchor = anchorBlock.getLocation();
        int blocked = 0;
        var cells = RefineryBlueprint.cells(type);
        for (var c : cells) {
            if (c.x() == RefineryBlueprint.ANCHOR_X && c.y() == 0 && c.z() == RefineryBlueprint.ANCHOR_Z) continue;
            int[] o = RefineryBlueprint.rotate(c.x(), c.z(), turns);
            Block b = anchor.getWorld().getBlockAt(anchor.getBlockX() + o[0], anchor.getBlockY() + c.y(), anchor.getBlockZ() + o[1]);
            if (!b.getType().isAir() && b.getType() != Material.SHORT_GRASS && b.getType() != Material.DEAD_BUSH) blocked++;
            if (c.y() == 0 && !b.getRelative(0, -1, 0).getType().isSolid()) blocked++;
        }
        if (blocked > 0) { event.setCancelled(true); p.sendMessage(ChatColor.RED + "The refinery needs a flat, clear 15 x 30 area (" + blocked + " blocks in the way)."); return; }
        Refinery refinery = new Refinery(anchor, type, p.getUniqueId(), turns);
        refineries.put(key(anchor), refinery); dirty = true; save();
        build(refinery);
        p.sendMessage(ChatColor.GOLD + type.label() + " refinery is rising. Right-click the home block to load spice or collect refined spice.");
    }

    private void build(Refinery refinery) {
        List<Block> blocks = cellBlocks(refinery.anchor, refinery.type, refinery.turns, true);
        var cells = RefineryBlueprint.cells(refinery.type).stream().filter(c -> !(c.x() == RefineryBlueprint.ANCHOR_X && c.y() == 0 && c.z() == RefineryBlueprint.ANCHOR_Z)).toList();
        Map<Integer, List<Integer>> byLayer = new TreeMap<>();
        for (int i = 0; i < cells.size(); i++) byLayer.computeIfAbsent(cells.get(i).y(), k -> new ArrayList<>()).add(i);
        Iterator<List<Integer>> layers = byLayer.values().iterator();
        new org.bukkit.scheduler.BukkitRunnable() {
            @Override public void run() {
                if (!layers.hasNext()) { cancel(); return; }
                for (int i : layers.next()) { blocks.get(i).setType(cells.get(i).material(), false); }
                refinery.anchor.getWorld().playSound(refinery.anchor, Sound.BLOCK_STONE_PLACE, 1f, 0.8f);
            }
        }.runTaskTimer(plugin, 5L, 4L);
    }

    @EventHandler public void onBreakRefinery(BlockBreakEvent event) {
        Refinery refinery = refineries.get(key(event.getBlock().getLocation()));
        if (refinery == null) return;
        event.setDropItems(false);
        World w = event.getBlock().getWorld(); Location at = event.getBlock().getLocation().add(0.5, 0.5, 0.5);
        refineries.remove(key(refinery.anchor)); dirty = true;
        for (Block b : cellBlocks(refinery.anchor, refinery.type, refinery.turns, true)) b.setType(Material.AIR, false);
        w.dropItemNaturally(at, refineryItem(refinery.type));
        if (refinery.state.raw > 0) w.dropItemNaturally(at, plugin.melange(Math.min(64, refinery.state.raw)));
        if (refinery.state.refined > 0) w.dropItemNaturally(at, plugin.refinedMelange(Math.min(64, refinery.state.refined)));
        save();
    }

    private void useRefinery(Player p, Refinery refinery, ItemStack held) {
        var spec = MachineRules.refinery(refinery.type); var s = refinery.state;
        if (held != null && plugin.isMelange(held)) {
            int n = held.getAmount(); s.raw += n; held.setAmount(0); dirty = true;
            p.sendActionBar(net.kyori.adventure.text.Component.text("Loaded " + n + " raw spice.", net.kyori.adventure.text.format.NamedTextColor.GOLD)); return;
        }
        if (held != null && held.getType() == Material.GLASS_BOTTLE && s.water > 0) {
            held.setAmount(held.getAmount() - 1); s.water--; dirty = true;
            ItemStack bottle = new ItemStack(Material.POTION); var meta = bottle.getItemMeta();
            if (meta instanceof org.bukkit.inventory.meta.PotionMeta pm) { pm.setBasePotionType(org.bukkit.potion.PotionType.WATER); bottle.setItemMeta(pm); }
            for (ItemStack rest : p.getInventory().addItem(bottle).values()) p.getWorld().dropItemNaturally(p.getLocation(), rest); return;
        }
        if (s.refined > 0 && !p.isSneaking()) {
            int n = Math.min(64, s.refined); s.refined -= n; dirty = true;
            for (ItemStack rest : p.getInventory().addItem(plugin.refinedMelange(n)).values()) p.getWorld().dropItemNaturally(p.getLocation(), rest); return;
        }
        p.sendActionBar(net.kyori.adventure.text.Component.text(refinery.type.label() + " refinery | raw " + s.raw + " | refined " + s.refined
            + (spec.waterCap() > 0 ? " | water " + s.water + "/" + spec.waterCap() : ""), net.kyori.adventure.text.format.NamedTextColor.GOLD));
    }

    private void tickRefineries() {
        for (Refinery refinery : new ArrayList<>(refineries.values())) {
            World w = refinery.anchor.getWorld();
            if (w == null || !w.isChunkLoaded(refinery.anchor.getBlockX() >> 4, refinery.anchor.getBlockZ() >> 4)) continue;
            var spec = MachineRules.refinery(refinery.type);
            if (refinery.state.tick(spec, 20) > 0) dirty = true;
            if (refinery.state.raw >= spec.rawPerBatch() && tickNo % 100 < 20) {
                w.spawnParticle(Particle.CAMPFIRE_COSY_SMOKE, refinery.anchor.clone().add(5, 8, 3), 4, 0.1, 0.3, 0.1, 0.01);
                if (w.getName().equalsIgnoreCase(arrakis()) && ThreadLocalRandom().nextDouble() < MachineRules.callChance(spec.vibration(), plugin.getConfig().getDouble("machines.worm-attraction", 1.0)) * 0.2)
                    worms.lure(refinery.anchor, plugin.getConfig().getDouble("machines.worm-range", 96));
            }
        }
        if (dirty) save();
    }


    // ---- persistence ----------------------------------------------------------------------------------------------------

    private void load() {
        if (!file.exists()) return;
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        for (Map<?, ?> m : yaml.getMapList("refineries")) {
            try {
                World w = Bukkit.getWorld(String.valueOf(m.get("world")));
                MachineRules.Type type = MachineRules.Type.parse(String.valueOf(m.get("type")));
                if (w == null || type == null) continue;
                Location anchor = new Location(w, ((Number) m.get("x")).intValue(), ((Number) m.get("y")).intValue(), ((Number) m.get("z")).intValue());
                Refinery r = new Refinery(anchor, type, UUID.fromString(String.valueOf(m.get("owner"))), ((Number) m.get("turns")).intValue());
                r.state.raw = ((Number) m.get("raw")).intValue(); r.state.refined = ((Number) m.get("refined")).intValue(); r.state.water = ((Number) m.get("water")).intValue();
                refineries.put(key(anchor), r);
            } catch (RuntimeException ex) { plugin.getLogger().warning("Skipped a bad refinery record: " + ex); }
        }
    }

    private void save() {
        dirty = false;
        YamlConfiguration yaml = new YamlConfiguration(); List<Map<String, Object>> list = new ArrayList<>();
        for (Refinery r : refineries.values()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("world", r.anchor.getWorld().getName()); m.put("x", r.anchor.getBlockX()); m.put("y", r.anchor.getBlockY()); m.put("z", r.anchor.getBlockZ());
            m.put("type", r.type.name()); m.put("owner", r.owner.toString()); m.put("turns", r.turns);
            m.put("raw", r.state.raw); m.put("refined", r.state.refined); m.put("water", r.state.water);
            list.add(m);
        }
        yaml.set("refineries", list);
        try { plugin.getDataFolder().mkdirs(); yaml.save(file); } catch (IOException ex) { plugin.getLogger().warning("Could not save refineries: " + ex.getMessage()); }
    }

    // ---- block-display armour -------------------------------------------------------------------------------------------

    private static final class Skin {
        private record Part(BlockDisplay display, boolean hopper) {}
        private final Sniffer host; private final List<Part> parts = new ArrayList<>(); private double fill = -1;
        Skin(Sniffer host, MachineRules.Type type, NamespacedKey marker) {
            this.host = host;
            boolean fremen = type == MachineRules.Type.FREMEN, sardaukar = type == MachineRules.Type.SARDAUKAR;
            Material hull = fremen ? Material.SMOOTH_SANDSTONE : sardaukar ? Material.GRAY_CONCRETE : Material.LIGHT_GRAY_CONCRETE;
            Material accent = fremen ? Material.ORANGE_TERRACOTTA : sardaukar ? Material.RED_CONCRETE : Material.YELLOW_CONCRETE;
            Material tread = fremen ? Material.BROWN_TERRACOTTA : Material.BLACKSTONE;
            add(marker, tread, -1.15f, 0.0f, -1.9f, 0.55f, 0.7f, 3.8f);
            add(marker, tread, 0.60f, 0.0f, -1.9f, 0.55f, 0.7f, 3.8f);
            add(marker, hull, -0.7f, 0.3f, -1.6f, 1.4f, 0.7f, 3.0f);
            add(marker, accent, -0.72f, 0.75f, -1.62f, 1.44f, 0.12f, 3.04f);
            add(marker, hull, -0.55f, 1.0f, -1.5f, 1.1f, 0.7f, 1.1f);
            add(marker, Material.LIGHT_BLUE_STAINED_GLASS, -0.45f, 1.1f, -0.45f, 0.9f, 0.45f, 0.1f);
            add(marker, Material.BLACK_CONCRETE, -0.2f, 1.7f, -1.4f, 0.25f, 0.6f, 0.25f);
            add(marker, hull, -0.45f, 0.45f, 1.4f, 0.9f, 0.5f, 0.5f);
            add(marker, tread, -0.5f, 0.25f, 1.9f, 1.0f, 0.55f, 0.35f);
            if (sardaukar) for (int i = 0; i < 4; i++) add(marker, Material.IRON_BLOCK, -0.45f + i * 0.3f, 0.5f, 2.2f, 0.12f, 0.5f, 0.35f);
            parts.add(new Part(spawn(marker, Material.ORANGE_CONCRETE, new Vector3f(-0.45f, 1.0f, -0.35f), new Vector3f(0.9f, 0.05f, 1.0f)), true));
        }
        private BlockDisplay spawn(NamespacedKey marker, Material m, Vector3f t, Vector3f s) {
            return host.getWorld().spawn(host.getLocation(), BlockDisplay.class, e -> {
                e.setBlock(m.createBlockData()); e.setTransformation(new Transformation(t, new Quaternionf(), s, new Quaternionf()));
                e.setPersistent(false); e.setTeleportDuration(2); e.setViewRange(1.0f);
                e.getPersistentDataContainer().set(marker, PersistentDataType.BYTE, (byte) 1);
            });
        }
        private void add(NamespacedKey marker, Material m, float x, float y, float z, float w, float h, float l) {
            parts.add(new Part(spawn(marker, m, new Vector3f(x, y, z), new Vector3f(w, h, l)), false));
        }
        /** Follows the host; the rear hopper grows with the load. */
        void tick(double load, boolean mining) {
            Location at = host.getLocation(); at.setPitch(0f);
            for (Part p : parts) {
                if (!p.display().isValid()) continue;
                p.display().teleport(at);
                if (p.hopper() && Math.abs(load - fill) > 0.04) {
                    fill = load;
                    var tr = p.display().getTransformation();
                    p.display().setTransformation(new Transformation(tr.getTranslation(), tr.getLeftRotation(), new Vector3f(0.9f, (float) (0.05 + 0.45 * Math.max(0, Math.min(1, load))), 1.0f), tr.getRightRotation()));
                }
            }
            if (mining && host.getTicksLived() % 10 == 0) host.getWorld().spawnParticle(Particle.CLOUD, at.clone().add(0, 0.3, 0), 2, 0.4, 0.1, 0.4, 0.01);
        }
        void remove() { parts.forEach(p -> p.display().remove()); parts.clear(); }
    }
}
