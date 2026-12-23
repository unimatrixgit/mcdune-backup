package com.dunerealms.jarvis;

import io.papermc.paper.entity.TeleportFlag;
import java.util.*;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.*;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.bukkit.Input;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.bukkit.event.entity.EntityDismountEvent;

/**
 * House ornithopters. A craft is an invisible armour stand (the vehicle) carrying a model display and a large interaction
 * box. The pilot steers with the input keys, swings to fire the house weapon and presses the hand-swap key to drop a bomb.
 * Fuel is Spice Paste on Arrakis and Alchemical Coal on every other planet. Bombs and weapons never break blocks.
 */
final class Ornithopters implements Listener {
    enum Weapon { LASER, BULLETS, NONE }

    /** The four houses. Seats include the pilot; speeds are blocks per second. */
    enum House {
        ATREIDES("atreides", "Atreides Ornithopter", NamedTextColor.GREEN, "rare", 8, 3, 14.0, 90, Weapon.LASER, 6.0),
        HARKONNEN("harkonnen", "Harkonnen Ornithopter", NamedTextColor.RED, "very_rare", 10, 2, 12.0, 160, Weapon.BULLETS, 3.5),
        CORRINO("corrino", "Corrino Ornithopter", NamedTextColor.GOLD, "legendary", 12, 4, 16.0, 120, Weapon.LASER, 8.0),
        ORDOS("ordos", "Ordos Shuttle", NamedTextColor.YELLOW, "very_rare", 9, 6, 10.0, 140, Weapon.BULLETS, 2.5);

        final String id, title, quality; final NamedTextColor color; final int mark, seats, hull; final double speed; final Weapon weapon; final double damage;
        House(String id, String title, NamedTextColor color, String quality, int mark, int seats, double speed, int hull, Weapon weapon, double damage) {
            this.id = id; this.title = title; this.color = color; this.quality = quality; this.mark = mark; this.seats = seats;
            this.speed = speed; this.hull = hull; this.weapon = weapon; this.damage = damage;
        }
        String template() { return "dr_s1_ornithopter_" + id; }
        static House of(String id) { for (var h : values()) if (h.id.equals(id)) return h; return null; }
    }

    static final int FUEL_CAPACITY = 600, FUEL_PER_ITEM = 120, BOMB_COOLDOWN = 80, GUN_COOLDOWN = 8, LASER_FUEL = 3;
    static final double LASER_RANGE = 48, BOMB_POWER = 3.0, ACCEL = 0.12, DRAG = 0.9, MAX_CLIMB = 0.35;

    static final NamespacedKey HOUSE = new NamespacedKey("dunerealms", "ornithopter_house");
    static final NamespacedKey FUEL = new NamespacedKey("dunerealms", "ornithopter_fuel");
    static final NamespacedKey HULL = new NamespacedKey("dunerealms", "ornithopter_hull");
    static final NamespacedKey OWNER = new NamespacedKey("dunerealms", "ornithopter_owner");
    static final NamespacedKey CRAFT = new NamespacedKey("dunerealms", "ornithopter_craft");
    private static final NamespacedKey ENGINE = new NamespacedKey("executableitems", "ei-id");

    /** Spice Paste on Arrakis, Alchemical Coal elsewhere. */
    static String fuelId(String world) { return "arrakis".equals(world) ? "spice_paste" : "alchemical_coal"; }

    static boolean isFuel(ItemStack item, String world) {
        if (item == null || item.isEmpty() || !item.hasItemMeta()) return false;
        return fuelId(world).equals(item.getItemMeta().getPersistentDataContainer().get(ENGINE, PersistentDataType.STRING));
    }

    /** Vertical and horizontal speed in blocks per tick for the pressed keys. Pure, so it can be unit tested. */
    static Vector steer(Vector velocity, double yawDegrees, boolean forward, boolean back, boolean left, boolean right,
                        boolean up, boolean down, double topSpeedPerSecond, boolean engine) {
        double top = topSpeedPerSecond / 20.0, yaw = Math.toRadians(yawDegrees);
        Vector heading = new Vector(-Math.sin(yaw), 0, Math.cos(yaw)), side = new Vector(Math.cos(yaw), 0, Math.sin(yaw));
        Vector wish = new Vector();
        if (engine) {
            if (forward) wish.add(heading); if (back) wish.subtract(heading.clone().multiply(0.5));
            if (left) wish.add(side); if (right) wish.subtract(side);
        }
        Vector next = velocity.clone();
        next.setX(next.getX() * DRAG + wish.getX() * ACCEL * top / 0.6);
        next.setZ(next.getZ() * DRAG + wish.getZ() * ACCEL * top / 0.6);
        double horizontal = Math.hypot(next.getX(), next.getZ());
        if (horizontal > top) { next.setX(next.getX() / horizontal * top); next.setZ(next.getZ() / horizontal * top); }
        double vertical = !engine ? -0.18 : up ? MAX_CLIMB * 0.6 : down ? -MAX_CLIMB * 0.6 : 0;
        next.setY(vertical);
        return next;
    }

    private final Plugin plugin;
    private final Map<UUID, Craft> crafts = new HashMap<>();
    private final Map<UUID, UUID> interactionToStand = new HashMap<>();
    private final Map<UUID, Input> inputs = new HashMap<>();
    private final List<Bomb> bombs = new ArrayList<>();

    private static final class Craft {
        final ArmorStand stand; final ItemDisplay display; final Interaction hitbox; final House house;
        Vector velocity = new Vector(); int gunCooldown, bombCooldown, wing; float roll;
        Craft(ArmorStand stand, ItemDisplay display, Interaction hitbox, House house) { this.stand = stand; this.display = display; this.hitbox = hitbox; this.house = house; }
        int fuel() { return stand.getPersistentDataContainer().getOrDefault(FUEL, PersistentDataType.INTEGER, 0); }
        void fuel(int value) { stand.getPersistentDataContainer().set(FUEL, PersistentDataType.INTEGER, Math.max(0, Math.min(FUEL_CAPACITY, value))); }
        int hull() { return stand.getPersistentDataContainer().getOrDefault(HULL, PersistentDataType.INTEGER, house.hull); }
        void hull(int value) { stand.getPersistentDataContainer().set(HULL, PersistentDataType.INTEGER, value); }
        Player pilot() { for (var e : stand.getPassengers()) if (e instanceof Player p) return p; return null; }
    }

    private record Bomb(ItemDisplay display, Vector velocity, UUID owner, int[] age) {}

    Ornithopters(Plugin plugin) {
        this.plugin = plugin;
        Bukkit.getPluginManager().registerEvents(this, plugin);
        for (var world : Bukkit.getWorlds()) for (var stand : world.getEntitiesByClass(ArmorStand.class)) adopt(stand);
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
    }

    // ---- items --------------------------------------------------------------------------------------------------

    /** The craft as an item: standard JARVIS metadata, identity key and its saved fuel and hull. */
    static ItemStack item(House house, int fuel, int hull) {
        var item = new ItemStack(Material.HEART_OF_THE_SEA);
        var meta = item.getItemMeta();
        meta.displayName(Component.text(house.title, house.color).decoration(TextDecoration.ITALIC, false));
        meta.setItemModel(new NamespacedKey("dunerealms", "ornithopter/" + house.id));
        meta.lore(List.of(
            Component.text(house.quality.replace('_', ' ').toUpperCase(Locale.ROOT) + " | MK " + EquipmentLoreStyle.roman(house.mark), NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false),
            Component.text("S1 · FLIGHT EQUIPMENT", NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false),
            Component.text(blurb(house), NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, true),
            Component.text("Fuel: Spice Paste on Arrakis, Alchemical Coal elsewhere.", NamedTextColor.DARK_GRAY).decoration(TextDecoration.ITALIC, false)));
        var data = meta.getPersistentDataContainer();
        data.set(ENGINE, PersistentDataType.STRING, house.template());
        data.set(HOUSE, PersistentDataType.STRING, house.id);
        data.set(FUEL, PersistentDataType.INTEGER, fuel);
        data.set(HULL, PersistentDataType.INTEGER, hull);
        data.set(ItemMetadataOverlay.QUALITY, PersistentDataType.STRING, house.quality);
        data.set(ItemMetadataOverlay.MARK, PersistentDataType.STRING, String.valueOf(house.mark));
        data.set(ItemMetadataOverlay.CLASS, PersistentDataType.STRING, "flight-equipment");
        data.set(ItemMetadataOverlay.POLICY, PersistentDataType.STRING, ItemMetadataPolicy.VERSION);
        item.setItemMeta(meta);
        return item;
    }

    private static String blurb(House house) {
        return switch (house) {
            case ATREIDES -> "Light dragonfly wings. Quick, quiet, loyal to its pilot.";
            case HARKONNEN -> "Armoured and brutal. Its slug-thrower never runs dry.";
            case CORRINO -> "Gilded for the Padishah. Twin lasers, the finest hull.";
            case ORDOS -> "A smuggler's shuttle. Room for cargo and friends.";
        };
    }

    static House houseOf(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return null;
        return House.of(item.getItemMeta().getPersistentDataContainer().get(HOUSE, PersistentDataType.STRING));
    }

    // ---- spawning -----------------------------------------------------------------------------------------------

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void place(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || event.getHand() != EquipmentSlot.HAND) return;
        var stack = event.getItem(); var house = houseOf(stack);
        if (house == null) return;
        event.setCancelled(true);
        var player = event.getPlayer(); var block = event.getClickedBlock();
        var at = block.getLocation().add(0.5, 1.0, 0.5); at.setYaw(player.getLocation().getYaw());
        if (!at.getBlock().isPassable() || !at.clone().add(0, 1, 0).getBlock().isPassable()) { player.sendActionBar(Component.text("No room to unfold the wings.", NamedTextColor.RED)); return; }
        var data = stack.getItemMeta().getPersistentDataContainer();
        int fuel = data.getOrDefault(FUEL, PersistentDataType.INTEGER, 0), hull = data.getOrDefault(HULL, PersistentDataType.INTEGER, house.hull);
        if (player.getGameMode() != GameMode.CREATIVE) stack.setAmount(stack.getAmount() - 1);
        spawn(at, house, player.getUniqueId(), fuel, hull);
    }

    Craft spawn(Location at, House house, UUID owner, int fuel, int hull) {
        var world = at.getWorld();
        var stand = world.spawn(at, ArmorStand.class, s -> {
            s.setInvisible(true); s.setGravity(false); s.setSilent(true); s.setInvulnerable(true); s.setPersistent(true); s.setBasePlate(false); s.setSmall(true);
            var d = s.getPersistentDataContainer();
            d.set(CRAFT, PersistentDataType.STRING, house.id); d.set(OWNER, PersistentDataType.STRING, owner.toString());
            d.set(FUEL, PersistentDataType.INTEGER, fuel); d.set(HULL, PersistentDataType.INTEGER, hull);
        });
        var display = world.spawn(at, ItemDisplay.class, d -> {
            d.setItemStack(item(house, 0, 0)); d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED);
            d.setTeleportDuration(3); d.setInterpolationDuration(4); d.setPersistent(true);
            d.setTransformation(transformation(0f));
            d.getPersistentDataContainer().set(CRAFT, PersistentDataType.STRING, "display");
        });
        var hitbox = world.spawn(at, Interaction.class, i -> {
            i.setInteractionWidth(3.0f); i.setInteractionHeight(1.6f); i.setPersistent(true);
            i.getPersistentDataContainer().set(CRAFT, PersistentDataType.STRING, "hitbox");
        });
        stand.addPassenger(display); stand.addPassenger(hitbox);
        var craft = new Craft(stand, display, hitbox, house);
        crafts.put(stand.getUniqueId(), craft); interactionToStand.put(hitbox.getUniqueId(), stand.getUniqueId());
        return craft;
    }

    /** The model is authored about 1 block wide at scale 1; the display scales it to a believable aircraft. */
    static Transformation transformation(float roll) {
        return new Transformation(new Vector3f(0, 0.5f, 0), new Quaternionf().rotateZ(roll),
            new Vector3f(3.2f, 3.2f, 3.2f), new Quaternionf());
    }

    @EventHandler public void loaded(EntitiesLoadEvent event) { for (var e : event.getEntities()) if (e instanceof ArmorStand s) adopt(s); }

    /** Picks up a craft after a restart; the display and hitbox are rediscovered among its passengers. */
    private void adopt(ArmorStand stand) {
        var house = House.of(stand.getPersistentDataContainer().get(CRAFT, PersistentDataType.STRING));
        if (house == null || crafts.containsKey(stand.getUniqueId())) return;
        ItemDisplay display = null; Interaction hitbox = null;
        for (var e : stand.getPassengers()) { if (e instanceof ItemDisplay d) display = d; if (e instanceof Interaction i) hitbox = i; }
        if (display == null || hitbox == null) { for (var e : stand.getPassengers()) if (!(e instanceof Player)) e.remove(); stand.remove(); return; }
        crafts.put(stand.getUniqueId(), new Craft(stand, display, hitbox, house)); interactionToStand.put(hitbox.getUniqueId(), stand.getUniqueId());
    }

    // ---- boarding, fuel, damage ---------------------------------------------------------------------------------

    private Craft craftOf(Entity entity) {
        var id = interactionToStand.get(entity.getUniqueId());
        return id == null ? crafts.get(entity.getUniqueId()) : crafts.get(id);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void board(PlayerInteractEntityEvent event) {
        var craft = craftOf(event.getRightClicked());
        if (craft == null) return;
        event.setCancelled(true);
        var player = event.getPlayer(); var held = player.getInventory().getItemInMainHand();
        if (isFuel(held, craft.stand.getWorld().getName())) {
            if (craft.fuel() + FUEL_PER_ITEM > FUEL_CAPACITY) { player.sendActionBar(Component.text("The tank is full.", NamedTextColor.GRAY)); return; }
            craft.fuel(craft.fuel() + FUEL_PER_ITEM); held.setAmount(held.getAmount() - 1);
            player.getWorld().playSound(craft.stand.getLocation(), Sound.BLOCK_BREWING_STAND_BREW, 0.8f, 1.2f);
            player.sendActionBar(Component.text("Fuel " + percent(craft.fuel(), FUEL_CAPACITY) + "%", NamedTextColor.GOLD));
            return;
        }
        if (PowerCells.isCell(held) && PowerCells.charge(held) > 0) {
            int room = FUEL_CAPACITY - craft.fuel();
            int seconds = Math.min(room, PowerCells.seconds(PowerCells.charge(held)));
            if (seconds <= 0) { player.sendActionBar(Component.text("The tank is full.", NamedTextColor.GRAY)); return; }
            int used = (int) Math.min(PowerCells.charge(held), (long) seconds * ExtraFuels.ALCHEMICAL_TICKS / FUEL_PER_ITEM + 1);
            craft.fuel(craft.fuel() + seconds);
            PowerCells.setCharge(held, PowerCells.charge(held) - used);
            player.getInventory().setItemInMainHand(held);
            player.sendActionBar(Component.text("Fuel " + percent(craft.fuel(), FUEL_CAPACITY) + "%  Cell " + PowerCells.percent(PowerCells.charge(held)) + "%", NamedTextColor.AQUA));
            return;
        }
        if (craft.stand.getPassengers().stream().filter(e -> e instanceof Player).count() >= craft.house.seats) { player.sendActionBar(Component.text("All seats are taken.", NamedTextColor.RED)); return; }
        craft.stand.addPassenger(player);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void damage(EntityDamageByEntityEvent event) {
        var craft = craftOf(event.getEntity());
        if (craft == null) return;
        event.setCancelled(true);
        if (event.getDamager() instanceof Player player && player.isSneaking() && owned(craft, player) && craft.pilot() == null && grounded(craft)) { pickUp(craft, player); return; }
        hurt(craft, Math.min(30, event.getFinalDamage()));
    }

    @EventHandler public void anyDamage(EntityDamageEvent event) { if (craftOf(event.getEntity()) != null) event.setCancelled(true); }

    private static boolean owned(Craft craft, Player player) {
        return player.getUniqueId().toString().equals(craft.stand.getPersistentDataContainer().get(OWNER, PersistentDataType.STRING)) || player.hasPermission("dunerealms.ornithopter.admin");
    }

    private void pickUp(Craft craft, Player player) {
        var item = item(craft.house, craft.fuel(), craft.hull());
        remove(craft);
        var left = player.getInventory().addItem(item);
        for (var rest : left.values()) player.getWorld().dropItemNaturally(player.getLocation(), rest);
    }

    private void hurt(Craft craft, double amount) {
        int hull = craft.hull() - (int) Math.ceil(amount);
        craft.hull(hull);
        craft.stand.getWorld().playSound(craft.stand.getLocation(), Sound.ENTITY_IRON_GOLEM_DAMAGE, 0.8f, 0.8f);
        if (hull > 0) return;
        var at = craft.stand.getLocation();
        for (var e : new ArrayList<>(craft.stand.getPassengers())) if (e instanceof Player p) craft.stand.removePassenger(p);
        remove(craft);
        at.getWorld().createExplosion(at, 2.5f, false, false);
        at.getWorld().spawnParticle(Particle.EXPLOSION, at, 3, 1, 0.5, 1);
    }

    private void remove(Craft craft) {
        crafts.remove(craft.stand.getUniqueId()); interactionToStand.remove(craft.hitbox.getUniqueId());
        craft.display.remove(); craft.hitbox.remove(); craft.stand.remove();
    }

    /** A pilot cannot step out in mid air. */
    @EventHandler(ignoreCancelled = true)
    public void dismount(EntityDismountEvent event) {
        if (!(event.getEntity() instanceof Player) || !(event.getDismounted() instanceof ArmorStand stand)) return;
        var craft = crafts.get(stand.getUniqueId());
        if (craft != null && !grounded(craft)) event.setCancelled(true);
    }

    @EventHandler public void input(PlayerInputEvent event) { inputs.put(event.getPlayer().getUniqueId(), event.getInput()); }
    @EventHandler public void quit(PlayerQuitEvent event) { inputs.remove(event.getPlayer().getUniqueId()); }

    // ---- weapons ------------------------------------------------------------------------------------------------

    @EventHandler(ignoreCancelled = true)
    public void fire(PlayerAnimationEvent event) {
        var craft = pilotedBy(event.getPlayer());
        if (craft == null || craft.gunCooldown > 0 || craft.house.weapon == Weapon.NONE) return;
        var player = event.getPlayer(); var eye = player.getEyeLocation(); var dir = eye.getDirection();
        if (craft.house.weapon == Weapon.LASER) {
            if (craft.fuel() < LASER_FUEL) { player.sendActionBar(Component.text("Not enough fuel for the laser.", NamedTextColor.RED)); return; }
            craft.fuel(craft.fuel() - LASER_FUEL);
        }
        craft.gunCooldown = GUN_COOLDOWN;
        var origin = craft.stand.getLocation().add(0, 1.2, 0).add(dir.clone().multiply(2.5));
        var hit = origin.getWorld().rayTrace(origin, dir, LASER_RANGE, FluidCollisionMode.NEVER, true, 0.3,
            e -> e instanceof LivingEntity && !e.equals(player) && !craft.stand.getPassengers().contains(e) && craftOf(e) == null);
        double reach = hit == null ? LASER_RANGE : hit.getHitPosition().distance(origin.toVector());
        var dust = new Particle.DustOptions(craft.house == House.CORRINO ? Color.fromRGB(255, 70, 50) : Color.fromRGB(80, 255, 140), 1.2f);
        for (double d = 0; d < reach; d += craft.house.weapon == Weapon.LASER ? 0.5 : 1.5) {
            var p = origin.clone().add(dir.clone().multiply(d));
            if (craft.house.weapon == Weapon.LASER) p.getWorld().spawnParticle(Particle.DUST, p, 1, 0, 0, 0, 0, dust);
            else p.getWorld().spawnParticle(Particle.CRIT, p, 1, 0, 0, 0, 0);
        }
        origin.getWorld().playSound(origin, craft.house.weapon == Weapon.LASER ? Sound.ENTITY_BREEZE_SHOOT : Sound.ENTITY_BLAZE_SHOOT, 0.9f, craft.house.weapon == Weapon.LASER ? 1.6f : 0.7f);
        if (hit != null && hit.getHitEntity() instanceof LivingEntity target && friendlyFireAllowed(player, target)) target.damage(craft.house.damage, player);
    }

    private static boolean friendlyFireAllowed(Player pilot, LivingEntity target) {
        return !(target instanceof Player other) || pilot.getWorld().getPVP() && !other.getUniqueId().equals(pilot.getUniqueId());
    }

    // Claim the swap before generic hand-swap listeners process a mounted pilot.
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void bomb(PlayerSwapHandItemsEvent event) {
        var craft = pilotedBy(event.getPlayer());
        if (craft == null || !event.getPlayer().equals(craft.pilot())) return;
        event.setCancelled(true);
        dropBomb(event.getPlayer(), craft);
    }

    static boolean takeTnt(org.bukkit.inventory.PlayerInventory inventory, boolean creative) {
        int slot = inventory.first(Material.TNT);
        if (slot < 0 && inventory.getItemInOffHand().getType() == Material.TNT) slot = 40;
        if (slot < 0) return false;
        var stack = inventory.getItem(slot);
        if (stack == null || stack.getType() != Material.TNT || stack.getAmount() < 1) return false;
        if (!creative) inventory.setItem(slot, stack.getAmount() == 1 ? null : stack.asQuantity(stack.getAmount() - 1));
        return true;
    }

    private void dropBomb(Player player, Craft craft) {
        if (craft.bombCooldown > 0) {
            player.sendActionBar(Component.text("Bomb reloading: " + ((craft.bombCooldown + 19) / 20) + "s", NamedTextColor.YELLOW));
            return;
        }
        if (!takeTnt(player.getInventory(), player.getGameMode() == GameMode.CREATIVE)) {
            player.sendActionBar(Component.text("Bombs need TNT in your inventory.", NamedTextColor.RED));
            return;
        }
        craft.bombCooldown = BOMB_COOLDOWN;
        var at = craft.stand.getLocation().add(0, 0.2, 0);
        var display = at.getWorld().spawn(at, ItemDisplay.class, d -> {
            d.setItemStack(new ItemStack(Material.TNT)); d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED);
            d.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(0.7f, 0.7f, 0.7f), new Quaternionf())); d.setTeleportDuration(1);
        });
        bombs.add(new Bomb(display, craft.velocity.clone().multiply(0.8), player.getUniqueId(), new int[]{0}));
        at.getWorld().playSound(at, Sound.ENTITY_TNT_PRIMED, 1f, 1f);
    }

    private void tickBombs() {
        for (var it = bombs.iterator(); it.hasNext(); ) {
            var bomb = it.next(); var display = bomb.display();
            if (!display.isValid()) { it.remove(); continue; }
            bomb.velocity().setY(Math.max(-1.6, bomb.velocity().getY() - 0.06)); bomb.age()[0]++;
            var next = display.getLocation().add(bomb.velocity());
            boolean landed = !next.getBlock().isPassable() || bomb.age()[0] > 200;
            var near = next.getWorld().getNearbyEntities(next, 0.8, 0.8, 0.8, e -> e instanceof LivingEntity && !e.getUniqueId().equals(bomb.owner()) && craftOf(e) == null && !(e instanceof ArmorStand));
            if (landed || !near.isEmpty()) {
                display.remove(); it.remove();
                var owner = Bukkit.getPlayer(bomb.owner());
                // Entities only: the explosion never destroys blocks or starts fires.
                next.getWorld().createExplosion(next, (float) BOMB_POWER, false, false, owner);
                continue;
            }
            display.teleport(next);
        }
    }

    // ---- flight -------------------------------------------------------------------------------------------------

    private Craft pilotedBy(Player player) {
        return player.getVehicle() instanceof ArmorStand stand ? crafts.get(stand.getUniqueId()) : null;
    }

    private static boolean grounded(Craft craft) {
        var loc = craft.stand.getLocation();
        return !loc.clone().subtract(0, 0.6, 0).getBlock().isPassable();
    }

    private static boolean blocked(Location at) {
        for (double dx : new double[]{-1.2, 0, 1.2}) for (double dz : new double[]{-1.2, 0, 1.2}) for (double dy : new double[]{0.3, 1.3}) {
            if (!at.clone().add(dx, dy, dz).getBlock().isPassable()) return true;
        }
        return false;
    }

    private void tick() {
        tickBombs();
        for (var craft : new ArrayList<>(crafts.values())) {
            if (!craft.stand.isValid()) { crafts.remove(craft.stand.getUniqueId()); continue; }
            if (craft.gunCooldown > 0) craft.gunCooldown--; if (craft.bombCooldown > 0) craft.bombCooldown--;
            // Storms batter aircraft that fly in the open: a little each second in gusts, more at the peak.
            if (craft.stand.getTicksLived() % 20 == 0 && !grounded(craft)) {
                int peril = Sandstorms.peril(craft.stand.getWorld());
                if (peril > 0 && craft.stand.getLocation().getWorld().getHighestBlockYAt(craft.stand.getLocation(), HeightMap.MOTION_BLOCKING) <= craft.stand.getLocation().getBlockY() + 1) { hurt(craft, peril == 2 ? 4 : 1); if (!craft.stand.isValid()) continue; }
            }
            var pilot = craft.pilot(); var input = pilot == null ? null : inputs.get(pilot.getUniqueId());
            boolean engine = pilot != null && craft.fuel() > 0;
            boolean ground = grounded(craft);
            if (engine && pilot.getTicksLived() % 20 == 0) craft.fuel(craft.fuel() - 1);
            if (!engine && ground) { craft.velocity = new Vector(); }
            else craft.velocity = steer(craft.velocity, pilot == null ? craft.stand.getLocation().getYaw() : pilot.getLocation().getYaw(),
                input != null && input.isForward(), input != null && input.isBackward(), input != null && input.isLeft(), input != null && input.isRight(),
                input != null && input.isJump(), input != null && input.isSneak(), craft.house.speed, engine);
            var from = craft.stand.getLocation(); var to = from.clone().add(craft.velocity);
            if (pilot != null) to.setYaw(pilot.getLocation().getYaw());
            if (blocked(to)) {
                double speed = craft.velocity.length() * 20;
                if (speed > 6) { hurt(craft, speed * 1.5); if (!craft.stand.isValid()) continue; }
                craft.velocity = new Vector(); to = from.clone();
            }
            if (to.getY() > to.getWorld().getMaxHeight() - 4) to.setY(to.getWorld().getMaxHeight() - 4);
            if (!to.equals(from)) craft.stand.teleport(to, TeleportFlag.EntityState.RETAIN_PASSENGERS);
            // The mounted display has its own yaw. Follow the actual carrier even after a blocked move.
            float heading = craft.stand.getLocation().getYaw();
            if (craft.display.getLocation().getYaw() != heading) craft.display.setRotation(heading, 0f);
            animate(craft, engine && !ground);
            if (pilot != null && pilot.getTicksLived() % 10 == 0) hud(craft, pilot);
        }
    }

    /** Gentle wing shimmer: the display rolls a few degrees while the engine runs. */
    private void animate(Craft craft, boolean flying) {
        if (craft.display.getTicksLived() % 6 != 0) return;
        craft.wing++;
        float roll = flying ? (craft.wing % 2 == 0 ? 0.05f : -0.05f) : 0f;
        craft.display.setInterpolationDelay(0); craft.display.setInterpolationDuration(6);
        craft.display.setTransformation(transformation(roll));
    }

    private void hud(Craft craft, Player pilot) {
        var color = craft.fuel() < FUEL_CAPACITY / 6 ? NamedTextColor.RED : NamedTextColor.GOLD;
        pilot.sendActionBar(Component.text("Fuel " + percent(craft.fuel(), FUEL_CAPACITY) + "%", color)
            .append(Component.text("   Hull " + percent(craft.hull(), craft.house.hull) + "%", NamedTextColor.GRAY))
            .append(Component.text("   Alt " + craft.stand.getLocation().getBlockY(), NamedTextColor.DARK_GRAY))
            .append(Component.text(craft.bombCooldown > 0 ? "   Bomb reloading " + ((craft.bombCooldown + 19) / 20) + "s" : (craft.house.weapon == Weapon.NONE ? "   [F] bomb" : "   [Swing] fire  [F] bomb"), NamedTextColor.DARK_GRAY)));
    }

    private static int percent(int value, int max) { return Math.max(0, Math.min(100, (int) Math.round(value * 100.0 / max))); }

    // ---- staff command ------------------------------------------------------------------------------------------

    @EventHandler(priority = EventPriority.LOWEST)
    public void command(PlayerCommandPreprocessEvent event) {
        var parts = event.getMessage().trim().split("\\s+");
        if (parts.length == 0 || !parts[0].equalsIgnoreCase("/ornithopter")) return;
        event.setCancelled(true);
        var player = event.getPlayer();
        if (parts.length == 2 && parts[1].equalsIgnoreCase("bomb")) {
            var craft = pilotedBy(player);
            if (craft == null || !player.equals(craft.pilot())) player.sendMessage("Pilot an ornithopter first.");
            else dropBomb(player, craft);
            return;
        }
        if (!player.hasPermission("dunerealms.ornithopter.admin")) { player.sendMessage(Component.text("You may not use this command.", NamedTextColor.RED)); return; }
        var house = parts.length >= 3 && parts[1].equalsIgnoreCase("give") ? House.of(parts[2].toLowerCase(Locale.ROOT)) : null;
        if (house == null) { player.sendMessage(Component.text("/ornithopter give <atreides|harkonnen|corrino|ordos>", NamedTextColor.GRAY)); return; }
        player.getInventory().addItem(item(house, 0, house.hull));
    }
}
