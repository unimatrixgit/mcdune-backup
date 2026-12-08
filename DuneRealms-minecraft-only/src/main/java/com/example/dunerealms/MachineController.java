package com.example.dunerealms;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Barrel;
import org.bukkit.block.Block;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.inventory.InventoryMoveItemEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.world.WorldLoadEvent;
import org.bukkit.event.world.WorldUnloadEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.persistence.PersistentDataType;

/** Native command and interaction boundary for the optional Arrakis and Salusa machine service. */
final class MachineController implements Listener, AutoCloseable {
    private static final Map<DuneCore, MachineController> ACTIVE = new HashMap<>();

    private final DuneCore core;
    private final MachineSupplies supplies = new MachineSupplies();
    private final MachineYardOwnership yardOwnership = new MachineYardOwnership();
    private final MachineProtection protection;
    private final MachineDeployment deployment;
    private final MachineYardWorker yardWorker;
    private final MachineDepositRecovery depositRecovery;
    private final MachineHarvesterWorker harvestWorker;
    private final MachineStockTransfers transfers;
    private final Map<UUID, MachineRefineryWorker> refineries = new HashMap<>();
    private final Map<UUID, MachineLedger.Position> marks = new HashMap<>();
    private final Map<UUID, UUID> deliveryMarks = new HashMap<>();
    private final Map<UUID, MachineLedger.Position> landmarkStarts = new HashMap<>();
    private final Map<UUID, MachineLedger.Position> landmarkEnds = new HashMap<>();
    private final Map<UUID, UUID> previews = new HashMap<>();

    static void startIfConfigured(DuneCore core) {
        if (!core.getConfig().getBoolean("spice-machines.enabled", false)) return;
        String planet = core.getConfig().getString("network.local-planet", "");
        if (!"arrakis".equals(planet) && !"kaitain".equals(planet)) return;
        Bukkit.getScheduler().runTask(core, () -> {
            if (ACTIVE.containsKey(core) || core.sharedDatabase() == null) return;
            try {
                var protection = new MachineProtection();
                var worms = new MachineWormLinks(core, planet.equals("kaitain"));
                try (var connection = core.sharedDatabase().connect()) {
                    MachineLedger.migrate(connection);
                    MachineYardJournal.migrate(connection);
                    MachineRoutes.migrate(connection);
                }
                var controller = new MachineController(core, protection, worms);
                ACTIVE.put(core, controller);
                core.getLogger().info("Protected spice machines ready");
            } catch (Exception failure) {
                core.getLogger().warning("Spice machines unavailable: " + failure.getClass().getSimpleName());
            }
        });
    }

    static void stop(DuneCore core) {
        var controller = ACTIVE.remove(core);
        if (controller != null) controller.close();
    }

    static boolean command(DuneCore core, CommandSender sender, String[] args) {
        if (args.length == 0) return false;
        var controller = ACTIVE.get(core);
        if (controller == null) return false;
        return controller.command(sender, args);
    }

    private MachineController(DuneCore core, MachineProtection protection, MachineWormLinks worms) {
        this.core = core;
        this.protection = protection;
        try {
            supplies.registerRecipes();
        } catch (RuntimeException failure) {
            supplies.close();
            throw failure;
        }
        var harvest = new MachineHarvest(core, protection);
        this.deployment = new MachineDeployment(core, supplies, protection);
        this.yardWorker = new MachineYardWorker(core, protection, supplies);
        this.depositRecovery = new MachineDepositRecovery(core, harvest);
        this.transfers = new MachineStockTransfers(core);
        this.harvestWorker = new MachineHarvesterWorker(core, new MachineHarvestCycle(core, harvest, depositRecovery), transfers, protection, worms);
        Bukkit.getPluginManager().registerEvents(yardOwnership, core);
        Bukkit.getPluginManager().registerEvents(this, core);
        Bukkit.getWorlds().forEach(this::startWorld);
        Bukkit.getOnlinePlayers().forEach(this::restoreRoutes);
    }

    private boolean command(CommandSender sender, String[] args) {
        String mode = args[0].toLowerCase(Locale.ROOT);
        if (!List.of("machine", "harvester", "refinery", "harvesterwand").contains(mode)) return false;
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Run this command as an in-game player.");
            return true;
        }
        respond(player, () -> {
            if (!mode.equals("machine")) {
                if (!sender.hasPermission("dune.admin")) throw new IllegalStateException("Machine goods are crafted at a workbench.");
                if (mode.equals("harvesterwand")) {
                    if (!player.getInventory().addItem(supplies.wand()).isEmpty()) throw new IllegalStateException("Free an inventory slot first.");
                    return;
                }
                var type = MachineRules.Type.parse(args.length == 2 ? args[1] : "");
                if (type == null) throw new IllegalStateException("Choose Fremen, House or Sardaukar.");
                var kind = mode.equals("harvester") ? MachineLedger.Kind.HARVESTER : MachineLedger.Kind.REFINERY;
                if (!player.getInventory().addItem(supplies.crate(kind, type)).isEmpty()) throw new IllegalStateException("Free an inventory slot first.");
                return;
            }
            if (!MachineProtection.eligible(player, player.getWorld()) || !scope(player.getWorld()))
                throw new IllegalStateException("Machine controls are available on Arrakis and Salusa in Survival.");
            playerCommand(player, args);
        });
        return true;
    }

    private void playerCommand(Player player, String[] args) throws Exception {
        String action = args.length >= 2 ? args[1].toLowerCase(Locale.ROOT) : "list";
        if (action.equals("list")) {
            var sites = new ArrayList<MachineYardJournal.Site>();
            core.transactNetworkInventory(player, connection -> {
                try { sites.addAll(MachineYardJournal.forOwner(connection, player.getUniqueId(), player.getWorld().getUID())); }
                catch (SQLException failure) { throw new IllegalStateException("Machine sites unavailable", failure); }
            });
            if (sites.isEmpty()) player.sendMessage("You have no machine sites in this world.");
            else for (var site : sites) player.sendMessage(site.kind() + " " + site.phase() + " at " + site.x() + "," + site.y() + "," + site.z() + " " + site.id());
            return;
        }
        if (args.length < 3) throw new IllegalArgumentException("Use /dune machine <resume|retire|recover|take|load|pause> <machine ID> [quantity].");
        UUID id = UUID.fromString(args[2]);
        switch (action) {
            case "resume", "retire" -> {
                if (!yardWorker.resume(player, id, action.equals("retire"))) throw new IllegalStateException("No unfinished owned machine site is available nearby.");
                if (action.equals("retire")) harvestWorker.stop(id);
            }
            case "recover" -> {
                if (!yardWorker.recoverHome(player, id)) throw new IllegalStateException("No owned missing machine home can be recovered here.");
                player.sendMessage("Machine home restored. Its stock remains in the machine.");
            }
            case "take" -> transfers.withdrawAll(player, id, locateHome(player, id));
            case "load" -> {
                if (args.length != 4) throw new IllegalArgumentException("Enter the amount of raw spice to load.");
                transfers.loadRefinery(player, id, locateHome(player, id), Integer.parseInt(args[3]));
            }
            case "pause" -> {
                updateRoute(player, id, null, null, null);
                harvestWorker.stop(id);
                player.sendMessage("Harvester paused.");
            }
            default -> throw new IllegalArgumentException("Use /dune machine <resume|retire|recover|take|load|pause> <machine ID> [quantity].");
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void interact(PlayerInteractEvent event) {
        Block block = event.getClickedBlock();
        Player owner = event.getPlayer();
        if (event.getHand() != EquipmentSlot.HAND || event.getAction() != Action.RIGHT_CLICK_BLOCK || block == null || !scope(block.getWorld())) return;
        var binding = MachineHome.identify(block);
        boolean wand = supplies.isWand(event.getItem());
        boolean wrench = supplies.isWrench(event.getItem());
        var crate = supplies.parse(event.getItem());
        if (binding == null && !wand && !wrench && crate == null) return;
        event.setCancelled(true);
        if (!MachineProtection.eligible(owner, block.getWorld())) return;
        respond(owner, () -> {
            if (binding != null) {
                if (!binding.owner().equals(owner.getUniqueId()) || !protection.allowed(owner, block, MachineProtection.Edit.BREAK))
                    throw new IllegalStateException("This machine belongs to another owner or is protected.");
                if (wrench) {
                    if (owner.isSneaking()) {
                        deliveryMarks.put(owner.getUniqueId(), binding.machine());
                        owner.sendMessage("Delivery home selected.");
                    } else confirmLandmarks(owner, binding);
                    return;
                }
                if (wand) {
                    if (owner.isSneaking()) {
                        deliveryMarks.put(owner.getUniqueId(), binding.machine());
                        owner.sendMessage("Delivery home selected. Use the wand normally on your harvester home to dispatch.");
                        return;
                    }
                    var area = marks.get(owner.getUniqueId());
                    if (area == null) throw new IllegalStateException("Use the wand on sand to choose a mining area first.");
                    var route = updateRoute(owner, binding.machine(), area, deliveryMarks.get(owner.getUniqueId()), null);
                    marks.remove(owner.getUniqueId());
                    deliveryMarks.remove(owner.getUniqueId());
                    harvestWorker.route(route);
                    owner.sendMessage("Harvester sent to the marked area.");
                } else {
                    transfers.withdrawAll(owner, binding.machine(), locateHome(owner, binding.machine()));
                }
                return;
            }
            if (wrench) {
                var actor = owner.getUniqueId();
                if (!landmarkOwnedBy(block, actor) || !protection.allowed(owner, block, MachineProtection.Edit.BREAK))
                    throw new IllegalStateException("Use the wrench on a Landmark Torch you own.");
                previews.remove(actor);
                if (landmarkStarts.get(actor) == null || landmarkEnds.remove(actor) != null) {
                    landmarkStarts.put(actor, position(block));
                    owner.sendMessage("First corner selected. Use the wrench on the opposite Landmark Torch.");
                } else {
                    landmarkEnds.put(actor, position(block));
                    owner.sendMessage("Second corner selected. Use the wrench on your harvester home to preview the work area.");
                }
                return;
            }
            if (wand) {
                if (!MachineProtection.openSand(block) || !protection.allowed(owner, block, MachineProtection.Edit.BREAK))
                    throw new IllegalStateException("Choose open sand where you can build.");
                marks.put(owner.getUniqueId(), position(block));
                owner.sendMessage("Mining area marked. Use the wand on your harvester home.");
                return;
            }
            int rotation = Math.floorMod(Math.round(owner.getLocation().getYaw() / 90F), 4);
            var reserved = deployment.deploy(owner, block, rotation).orElseThrow(() -> new IllegalStateException("The machine needs clear, loaded ground in its home world."));
            yardWorker.enqueue(reserved);
            owner.sendMessage("Site reserved. Machine ID: " + reserved.stock().id());
        });
    }

    private MachineLedger.Position locateHome(Player owner, UUID id) throws Exception {
        var home = new MachineLedger.Position[1];
        core.transactNetworkInventory(owner, connection -> {
            try {
                var row = MachineLedger.lock(connection, id, owner.getUniqueId());
                if (row != null) home[0] = row.home();
            } catch (SQLException failure) { throw new IllegalStateException("Machine unavailable", failure); }
        });
        if (home[0] == null || !owner.getWorld().getUID().equals(home[0].world())
            || !owner.getWorld().isChunkLoaded(home[0].x() >> 4, home[0].z() >> 4))
            throw new IllegalStateException("Machine home must be loaded in your current world.");
        var block = owner.getWorld().getBlockAt(home[0].x(), home[0].y(), home[0].z());
        if (!protection.allowed(owner, block, MachineProtection.Edit.BREAK)) throw new IllegalStateException("Machine home is protected.");
        return home[0];
    }

    private MachineRoutes.Route updateRoute(Player owner, UUID id, MachineLedger.Position area, UUID refinery,
                                            HarvesterWorkArea bounds) throws Exception {
        var home = locateHome(owner, id);
        if (owner.getLocation().distanceSquared(owner.getWorld().getBlockAt(home.x(), home.y(), home.z()).getLocation()) > 36)
            throw new IllegalStateException("Stand next to your harvester home.");
        var result = new MachineRoutes.Route[1];
        core.transactNetworkInventory(owner, connection -> {
            try {
                var row = MachineLedger.lock(connection, id, owner.getUniqueId());
                if (row == null) throw new IllegalStateException("Harvester does not belong to you.");
                if (area == null) MachineRoutes.remove(connection, id);
                else result[0] = MachineRoutes.set(connection, row, area, refinery, bounds);
            } catch (SQLException failure) { throw new IllegalStateException("Could not save your machine route", failure); }
        });
        return result[0];
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void placeLandmark(BlockPlaceEvent event) {
        Block at = event.getBlockPlaced();
        if (!scope(at.getWorld()) || !event.canBuild() || at.getType() != Material.REDSTONE_TORCH) return;
        var data = at.getChunk().getPersistentDataContainer();
        if (supplies.isLandmark(event.getItemInHand()))
            data.set(landmarkKey(at), PersistentDataType.STRING,
                event.getPlayer().getUniqueId().toString());
        else data.remove(landmarkKey(at));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void removeLandmark(BlockBreakEvent event) {
        Block at = event.getBlock();
        if (at.getType() == Material.REDSTONE_TORCH && scope(at.getWorld()))
            at.getChunk().getPersistentDataContainer().remove(landmarkKey(at));
    }

    private static NamespacedKey landmarkKey(Block at) {
        return new NamespacedKey("dunerealms", "landmark_" + (at.getX() & 15) + "_" + at.getY() + "_" + (at.getZ() & 15));
    }

    private static boolean landmarkOwnedBy(Block at, UUID owner) {
        return at.getType() == Material.REDSTONE_TORCH && owner.toString().equals(
            at.getChunk().getPersistentDataContainer().get(landmarkKey(at), PersistentDataType.STRING));
    }

    private void confirmLandmarks(Player owner, MachineHome.Binding home) throws Exception {
        UUID actor = owner.getUniqueId();
        var first = landmarkStarts.get(actor);
        var second = landmarkEnds.get(actor);
        World world = owner.getWorld();
        if (!validLandmark(owner, first) || !validLandmark(owner, second) || first.equals(second))
            throw new IllegalStateException("Link two distinct, loaded Landmark Torches in this world.");
        var bounds = HarvesterWorkArea.between(HarvesterWorkArea.spiceProfile(world.getName()),
            first.x(), first.z(), second.x(), second.z());
        if (!home.machine().equals(previews.get(actor))) {
            previews.put(actor, home.machine());
            owner.sendMessage("Work area: " + bounds.width() + " × " + bounds.depth() + " from "
                + bounds.minX() + ", " + bounds.minZ() + " to " + bounds.maxX() + ", " + bounds.maxZ()
                + ". Use the wrench on this home again to dispatch.");
            return;
        }
        var center = new MachineLedger.Position(world.getUID(), bounds.minX() + bounds.width() / 2,
            first.y(), bounds.minZ() + bounds.depth() / 2);
        var route = updateRoute(owner, home.machine(), center, deliveryMarks.get(actor), bounds);
        harvestWorker.route(route);
        clearLandmarks(actor);
        deliveryMarks.remove(actor);
        owner.sendMessage("Harvester dispatched to the marked work area.");
    }

    private boolean validLandmark(Player player, MachineLedger.Position marker) {
        World world = player.getWorld();
        if (marker == null || !world.getUID().equals(marker.world()) || !world.isChunkLoaded(marker.x() >> 4, marker.z() >> 4))
            return false;
        Block at = world.getBlockAt(marker.x(), marker.y(), marker.z());
        return landmarkOwnedBy(at, player.getUniqueId()) && protection.allowed(player, at, MachineProtection.Edit.BREAK);
    }

    private void clearLandmarks(UUID actor) {
        landmarkStarts.remove(actor);
        landmarkEnds.remove(actor);
        previews.remove(actor);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void inventoryOpen(InventoryOpenEvent event) {
        if (machineInventory(event.getInventory())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void hopper(InventoryMoveItemEvent event) {
        if (machineInventory(event.getSource()) || machineInventory(event.getDestination())) event.setCancelled(true);
    }

    private static boolean machineInventory(Inventory inventory) {
        return inventory.getHolder() instanceof Barrel barrel && MachineHome.identify(barrel.getBlock()) != null;
    }

    @EventHandler public void worldLoad(WorldLoadEvent event) { startWorld(event.getWorld()); }
    @EventHandler(ignoreCancelled = true) public void worldUnload(WorldUnloadEvent event) {
        var worker = refineries.remove(event.getWorld().getUID());
        if (worker != null) worker.close();
    }

    @EventHandler(priority = EventPriority.MONITOR) public void join(PlayerJoinEvent event) { restoreRoutes(event.getPlayer()); }
    @EventHandler public void movedWorld(PlayerChangedWorldEvent event) { restoreRoutes(event.getPlayer()); }
    @EventHandler public void quit(PlayerQuitEvent event) {
        marks.remove(event.getPlayer().getUniqueId());
        deliveryMarks.remove(event.getPlayer().getUniqueId());
        clearLandmarks(event.getPlayer().getUniqueId());
        harvestWorker.pauseOwner(event.getPlayer().getUniqueId());
    }

    private void restoreRoutes(Player player) {
        UUID owner = player.getUniqueId();
        harvestWorker.pauseOwner(owner);
        if (!scope(player.getWorld())) return;
        Bukkit.getScheduler().runTask(core, () -> {
            if (!MachineProtection.eligible(player, player.getWorld())) return;
            var routes = new ArrayList<MachineRoutes.Route>();
            respond(player, () -> core.transactNetworkInventory(player, connection -> {
                try { routes.addAll(MachineRoutes.forOwner(connection, owner)); }
                catch (SQLException failure) { throw new IllegalStateException("Could not restore harvester routes", failure); }
            }));
            routes.forEach(harvestWorker::route);
        });
    }

    private void startWorld(World world) {
        if (scope(world)) refineries.computeIfAbsent(world.getUID(), id -> new MachineRefineryWorker(core, world));
    }

    private static MachineLedger.Position position(Block block) {
        return new MachineLedger.Position(block.getWorld().getUID(), block.getX(), block.getY(), block.getZ());
    }

    private static boolean scope(World world) {
        return world.getEnvironment() == World.Environment.NORMAL
            && (world.getName().equals("arrakis") || world.getName().equals("salusa_secundus"));
    }

    private static void respond(Player player, CheckedAction work) {
        try { work.run(); }
        catch (IllegalArgumentException | IllegalStateException denied) { player.sendMessage(denied.getMessage()); }
        catch (Exception failure) { player.sendMessage("Machine storage is temporarily unavailable."); }
    }

    @FunctionalInterface private interface CheckedAction { void run() throws Exception; }

    @Override public void close() {
        HandlerList.unregisterAll(this);
        HandlerList.unregisterAll(yardOwnership);
        harvestWorker.close();
        yardWorker.close();
        depositRecovery.close();
        refineries.values().forEach(MachineRefineryWorker::close);
        refineries.clear();
        supplies.close();
    }
}
