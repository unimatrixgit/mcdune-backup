package com.dunerealms.jarvis;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.event.inventory.FurnaceExtractEvent;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.persistence.PersistentDataType;

final class LetoQuestObservations implements Listener {
    private static final NamespacedKey CHARACTER = new NamespacedKey("dunerealms", "quest_character");

    record Contact(String kind, String server, World.Environment dimension) {}

    static final Map<String, Contact> CONTACTS = Map.of(
            "leto_runner", new Contact("leto_contact_runner", "lobby", World.Environment.NORMAL),
            "leto_steward", new Contact("leto_contact_steward", "arrakis", World.Environment.NORMAL),
            "leto_archivist", new Contact("leto_contact_archivist", "caladan", World.Environment.NORMAL),
            "leto_informer", new Contact("leto_contact_informer", "giedi-prime", World.Environment.NORMAL),
            "leto_courtier", new Contact("leto_contact_courtier", "kaitain", World.Environment.NORMAL),
            "leto_navigator", new Contact("leto_contact_navigator", "sigma-draconis-iv", World.Environment.THE_END),
            "leto_stilgar", new Contact("leto_contact_finale", "arrakis", World.Environment.NORMAL)
    );

    static java.util.List<ExchangeInventory.SupplyTask> extendSupplies(java.util.List<ExchangeInventory.SupplyTask> existing) {
        var tasks = new java.util.ArrayList<>(existing);
        tasks.add(new ExchangeInventory.SupplyTask("POL-LETO-WATER", "leto_gather_water", "bottled_water", 12, "arrakis", "leto_waterkeeper"));
        tasks.add(new ExchangeInventory.SupplyTask("POL-LETO-JACURUTU", "leto_gather_spice", "spice", 16, "arrakis", "leto_ecologist"));
        return java.util.List.copyOf(tasks);
    }

    static void register(org.bukkit.plugin.java.JavaPlugin plugin, QuestObservations receipts, String server) {
        if (plugin.getConfig().getBoolean("golden-path.enabled", false)) {
            org.bukkit.Bukkit.getPluginManager().registerEvents(new LetoQuestObservations(receipts, server), plugin);
        }
    }

    private final QuestObservations receipts;
    private final String server;

    LetoQuestObservations(QuestObservations receipts, String server) {
        this.receipts = receipts;
        this.server = server;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void contact(PlayerInteractEntityEvent event) {
        // The Citizens menu listener intentionally cancels the vanilla interaction.
        if (event.getHand() != EquipmentSlot.HAND) return;
        var player = event.getPlayer();
        if (!eligible(player)) return;
        var contact = event.getRightClicked();
        if (!(contact instanceof org.bukkit.entity.LivingEntity) || !contact.getWorld().equals(player.getWorld())
                || contact.getLocation().distanceSquared(player.getLocation()) > 25) return;
        String role = contact.getPersistentDataContainer().get(CHARACTER, PersistentDataType.STRING);
        if (role == null) return;
        Contact proof = CONTACTS.get(role);
        if (proof == null || !proof.server().equals(server) || proof.dimension() != player.getWorld().getEnvironment()) return;
        UUID id = UUID.nameUUIDFromBytes(("golden-path:S01:" + player.getUniqueId() + ":" + proof.kind()).getBytes(StandardCharsets.UTF_8));
        receipts.letoContact(player, proof.kind(), id, role);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void mined(BlockDropItemEvent event) {
        Player player = event.getPlayer();
        if (!eligible(player)) return;
        var source = event.getBlockState();
        var dimension = source.getWorld().getEnvironment();
        String kind;
        Material item;
        int target;
        if (server.equals("caladan") && dimension == World.Environment.NORMAL
                && (source.getType() == Material.KELP || source.getType() == Material.KELP_PLANT)) {
            kind = "leto_gather_kelp"; item = Material.KELP; target = 32;
        } else if (server.equals("giedi-prime") && dimension == World.Environment.NETHER
                && source.getType() == Material.ANCIENT_DEBRIS) {
            kind = "leto_gather_debris"; item = Material.ANCIENT_DEBRIS; target = 6;
        } else if (server.equals("sigma-draconis-iv") && dimension == World.Environment.NORMAL
                && (source.getType() == Material.DIAMOND_ORE || source.getType() == Material.DEEPSLATE_DIAMOND_ORE)) {
            kind = "leto_gather_diamond"; item = Material.DIAMOND; target = 2;
        } else return;
        int amount = event.getItems().stream().map(org.bukkit.entity.Item::getItemStack)
                .filter(stack -> stack.getType() == item).mapToInt(org.bukkit.inventory.ItemStack::getAmount).sum();
        if (amount > 0) receipts.letoGather(player, kind, UUID.randomUUID(), Math.min(target, amount), dimension);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void iron(FurnaceExtractEvent event) {
        var dimension = event.getBlock().getWorld().getEnvironment();
        if (server.equals("kaitain") && dimension == World.Environment.NORMAL
                && eligible(event.getPlayer()) && event.getItemType() == Material.IRON_INGOT && event.getItemAmount() > 0) {
            receipts.letoGather(event.getPlayer(), "leto_gather_iron", UUID.randomUUID(),
                    Math.min(16, event.getItemAmount()), dimension);
        }
    }

    private static boolean eligible(Player player) {
        return player.isOnline() && !player.isDead()
                && (player.getGameMode() == GameMode.SURVIVAL || player.getGameMode() == GameMode.ADVENTURE);
    }
}
