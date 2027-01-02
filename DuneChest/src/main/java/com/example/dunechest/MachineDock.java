package com.example.dunechest;

import java.util.*;
import net.kyori.adventure.text.Component;
import org.bukkit.*;
import org.bukkit.block.*;
import org.bukkit.block.data.Directional;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.block.*;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.*;
import org.bukkit.persistence.PersistentDataType;

final class MachineDock implements Listener {
    private static NamespacedKey key(String id) { return new NamespacedKey("dunetekkit", id); }
    private static final NamespacedKey TREE = key("chopblock_owner"), QUARRY = key("quarry_owner"),
        PUMP = key("is_fluid_pump"), PAUSED = key("dock_paused"),
        LINK = new NamespacedKey("dunerealms","ixian_farm_chest_link"),
        OUTPUT = new NamespacedKey("dunerealms","ixian_linked_output");
    private final DuneChest plugin;
    MachineDock(DuneChest plugin) { this.plugin = plugin; }

    static boolean machine(TileState tile) {
        var tags = tile.getPersistentDataContainer();
        return tags.has(TREE) || tags.has(QUARRY);
    }
    private static boolean tree(Barrel b) { return b.getPersistentDataContainer().has(TREE); }
    private static boolean dual(Barrel b) { return tree(b) || BucketStation.kind(b.getPersistentDataContainer()) != null; }
    private static boolean owns(Barrel b, Player p) {
        return p.getUniqueId().toString().equals(b.getPersistentDataContainer().get(Livestock.kind(b)!=null ? Livestock.OWNER : tree(b)?TREE:QUARRY,PersistentDataType.STRING));
    }
    static String link(TileState b) { return b.getPersistentDataContainer().get(LINK,PersistentDataType.STRING); }
    static BlockFace side(BlockFace front, boolean input) {
        var right = switch(front) {
            case NORTH -> BlockFace.EAST;
            case EAST -> BlockFace.SOUTH;
            case SOUTH -> BlockFace.WEST;
            case WEST -> BlockFace.NORTH;
            default -> throw new IllegalArgumentException("Expected horizontal machine");
        };
        return input ? right : right.getOppositeFace();
    }
    private static Block neighbor(Barrel b, boolean input) {
        return b.getBlock().getRelative(side(((Directional)b.getBlockData()).getFacing(),input));
    }
    private static boolean loaded(Block b) {
        return b.getWorld().isChunkLoaded(b.getX() >> 4,b.getZ() >> 4);
    }
    static Inventory inventory(Barrel b, boolean input) {
        String id = link(b);
        if (id == null) return b.getInventory(); // Existing standalone machines keep their stock.
        Block at = neighbor(b,input);
        if (BucketStation.kind(b.getPersistentDataContainer()) != null) {
            if (!loaded(at) || !(at.getState(false) instanceof Barrel ender) || !id.equals(link(ender))) return null;
            return org.bukkit.plugin.java.JavaPlugin.getPlugin(DuneChest.class).storage()
                    .stationInventory(at, UUID.fromString(b.getPersistentDataContainer().get(QUARRY,PersistentDataType.STRING)));
        }
        if (!loaded(at) || at.getType() != (input ? Material.TRAPPED_CHEST : Material.BARREL)
            || !(at.getState(false) instanceof Container chest) || !id.equals(link(chest))) return null;
        if (input) return ((Chest)chest).getBlockInventory();
        return chest.getPersistentDataContainer().has(OUTPUT) ? chest.getInventory() : null;
    }
    static boolean paused(Barrel b) { return b.getPersistentDataContainer().has(PAUSED); }

    static void attach(DuneChest plugin, Block block, Player player) {
        if (!player.isOnline() || player.getWorld()!=block.getWorld() || !loaded(block) || !(block.getState(false) instanceof Barrel b) || !owns(b,player)
            || link(b)!=null || !player.hasPermission("dunetekkit.chest.use")) return;
        var left = neighbor(b,false);
        var right = neighbor(b,true);
        var livestock = Livestock.kind(b);
        boolean feed = Livestock.feedOnly(livestock);
        var targets = dual(b) ? List.of(left,right) : List.of(feed ? right : left);
        for (Block target : targets) {
            if (!loaded(target) || !target.getType().isAir() || !target.getWorld().getWorldBorder().isInside(target.getLocation())) {
                if (livestock != null) player.sendMessage("Clear the " + (feed ? "right" : "left") + " side and sneak-right-click the machine with an empty hand.");
                else player.sendMessage(dual(b) ? "Clear both sides and use Connect storage." : "Clear the left side and use Connect storage.");
                return;
            }
        }
        var originals = new ArrayList<BlockState>();
        String id = UUID.randomUUID().toString();
        boolean station = BucketStation.kind(b.getPersistentDataContainer()) != null;
        boolean bound = false, second = false, done = false;
        try {
            for (Block at : targets) {
                if (!at.getType().isAir()) return;
                Material type = station || at.equals(left) ? Material.BARREL : Material.TRAPPED_CHEST;
                var before = at.getState();
                originals.add(before);
                var shape = (Directional)type.createBlockData();
                shape.setFacing(((Directional)b.getBlockData()).getFacing());
                at.setBlockData(shape,false);
                var place = new BlockPlaceEvent(at,before,block,new ItemStack(type),player,true,EquipmentSlot.HAND);
                Bukkit.getPluginManager().callEvent(place);
                if (place.isCancelled() || !place.canBuild() || at.getType()!=type) return;
                var chest = (Container)at.getState(false);
                chest.getPersistentDataContainer().set(LINK,PersistentDataType.STRING,id);
                if (!station && at.equals(left)) chest.getPersistentDataContainer().set(OUTPUT,PersistentDataType.BYTE,(byte)1);
                chest.customName(Component.text(at.equals(left) ? "Linked Ender Chest" : feed ? "Breeder Feed" : "Saplings"));
                if (!chest.update(false,false)) return;
            }
            if (station) {
                bound = plugin.storage().bindDock(left,player,false,"Bucket output");
                if (!bound) return;
                second = plugin.storage().bindDock(right,player,false,"Bucket input");
                if (!second) return;
            } else if (!feed) {
                bound = plugin.storage().bindHarvesterOutput(left,player);
                if (!bound) return;
            }
            b.getPersistentDataContainer().set(LINK,PersistentDataType.STRING,id);
            done = b.update(false,false);
        } finally {
            if (!done) {
                if (second) plugin.storage().undoStationChest(right);
                if (bound && station) plugin.storage().undoStationChest(left);
                else if (bound) plugin.storage().releaseHarvesterOutput(left,player.getUniqueId());
                b.getPersistentDataContainer().remove(LINK);
                for (var original : originals) original.update(true,false);
                player.sendMessage("Storage setup failed. Check building access and try again.");
            }
        }
    }

    @EventHandler(priority=EventPriority.HIGH,ignoreCancelled=true)
    public void protectStock(BlockBreakEvent e) {
        if (e.getBlock().getType()!=Material.TRAPPED_CHEST || !(e.getBlock().getState(false) instanceof Chest c)) return;
        String id=link(c);
        if (id==null) return;
        for(var face:List.of(BlockFace.NORTH,BlockFace.SOUTH,BlockFace.EAST,BlockFace.WEST)){
            Block at=e.getBlock().getRelative(face);
            if (!loaded(at) || at.getState(false) instanceof Barrel b && (dual(b) || Livestock.feedOnly(Livestock.kind(b))) && id.equals(link(b))) {
                e.setCancelled(true);
                e.getPlayer().sendMessage("Dismantle the linked machine first.");
                return;
            }
        }
    }

    private static final class Panel implements InventoryHolder {
        final Block at;
        final Inventory menu;
        Panel(Barrel b) {
            at = b.getBlock();
            menu = Bukkit.createInventory(this,9,Component.text(BucketStation.kind(b.getPersistentDataContainer()) != null ? BucketStation.kind(b.getPersistentDataContainer()).title : tree(b)?"Chopblock":b.getPersistentDataContainer().has(PUMP)?"Fluid Pump":Quarry.tier(b.getPersistentDataContainer()).name));
        }
        public Inventory getInventory() { return menu; }
        void button(int slot, Material material, String label) {
            var item = new ItemStack(material);
            item.editMeta(meta -> meta.displayName(Component.text(label)));
            menu.setItem(slot,item);
        }
    }

    private void open(Player player, Barrel b) {
        var panel = new Panel(b);
        if (link(b)==null) panel.button(0,Material.CHEST,"Connect storage");
        else {
            panel.button(0,Material.ENDER_CHEST,"Open linked output");
            panel.button(1,Material.ORANGE_DYE,"Output colours");
            if (dual(b) && !tree(b)) {
                panel.button(6,Material.CYAN_DYE,"Input colours");
                panel.button(7,Material.ENDER_CHEST,"Bucket input");
            }
            if (tree(b)) panel.button(7,Material.TRAPPED_CHEST,"Saplings and planting stock");
        }
        panel.button(4,paused(b)?Material.LIME_DYE:Material.RED_DYE,paused(b)?"Resume":"Pause");
        if (tree(b)) {
            var tags=b.getPersistentDataContainer();
            String stock=tags.get(key("chopblock_seed"),PersistentDataType.STRING);
            boolean orchard=tags.has(key("chopblock_orchard"));
            panel.button(3,Material.COCOA_BEANS,"Pick coffee, cocoa, hazelnuts and apples");
            panel.button(6,stock==null?Material.OAK_SAPLING:Material.valueOf(stock),
                orchard?"Orchard":stock==null?"Right-click with sapling or mushroom":stock.replace('_',' ')+(tags.has(key("chopblock_giant")) && tags.get(key("chopblock_giant"),PersistentDataType.BYTE)==1?" 2x2":" 1x1"));
        }
        panel.button(8,Material.BARREL,"Internal inventory");
        player.openInventory(panel.menu);
    }

    @EventHandler(priority=EventPriority.HIGH,ignoreCancelled=true)
    public void interact(PlayerInteractEvent event) {
        if (event.getAction()!=Action.RIGHT_CLICK_BLOCK || event.getHand()!=EquipmentSlot.HAND
            || event.getItem()!=null && !event.getItem().isEmpty()
            || !(event.getClickedBlock().getState(false) instanceof Barrel b) || !machine(b)) return;
        event.setCancelled(true);
        if (owns(b,event.getPlayer())) open(event.getPlayer(),b);
    }
    @EventHandler public void drag(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder() instanceof Panel) e.setCancelled(true);
    }
    @EventHandler public void click(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder() instanceof Panel panel)) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player p) || e.getRawSlot()<0 || e.getRawSlot()>=9) return;
        int slot=e.getRawSlot();
        Bukkit.getScheduler().runTask(plugin,()->{
            Block at=panel.at;
            if (!p.isOnline() || p.getOpenInventory().getTopInventory().getHolder()!=panel || p.getWorld()!=at.getWorld()
                || p.getLocation().distanceSquared(at.getLocation())>64 || !loaded(at)
                || !(at.getState(false) instanceof Barrel b) || !owns(b,p)) return;
            if (slot==3 && tree(b)) {
                if (b.getPersistentDataContainer().has(key("chopblock_wood"))) {
                    p.sendMessage("Finish cutting the current tree first.");
                    return;
                }
                var tags=b.getPersistentDataContainer();
                tags.remove(key("chopblock_seed"));
                tags.remove(key("chopblock_giant"));
                tags.set(key("chopblock_orchard"),PersistentDataType.BYTE,(byte)1);
                b.update(false,false);
                open(p,b);
            } else if (slot==4) {
                if (paused(b)) b.getPersistentDataContainer().remove(PAUSED);
                else b.getPersistentDataContainer().set(PAUSED,PersistentDataType.BYTE,(byte)1);
                b.update(false,false);
                open(p,b);
            } else if (slot==8) p.openInventory(b.getInventory());
            else if (slot==0 && link(b)==null) {
                attach(plugin,at,p);
                if (at.getState(false) instanceof Barrel current) open(p,current);
            } else if (link(b)!=null && p.hasPermission("dunetekkit.chest.use")) {
                if (slot==6 && dual(b) && !tree(b) && inventory(b,true)!=null) plugin.storage().tuneMenu(p,StorageData.key(neighbor(b,true)));
                if (slot==1 && inventory(b,false)!=null) plugin.storage().tuneMenu(p,StorageData.key(neighbor(b,false)));
                if (slot==0 || slot==7 && dual(b)) {
                    var inv=inventory(b,slot==7);
                    if (inv!=null) p.openInventory(inv);
                    else p.sendMessage("Linked chest missing or unloaded.");
                }
            }
        });
    }
}
