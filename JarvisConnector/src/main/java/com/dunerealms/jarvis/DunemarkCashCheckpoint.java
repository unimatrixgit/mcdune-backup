package com.dunerealms.jarvis;

import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

final class DunemarkCashCheckpoint {
    private static final NamespacedKey SERIAL = new NamespacedKey("dunerealms", "dunemark_serial");
    private static final NamespacedKey DENOMINATION = new NamespacedKey("dunerealms", "dunemark_denomination");
    private static final NamespacedKey DISPLAY = new NamespacedKey("dunerealms", "dunemark_display");

    record Piece(UUID serial, DunemarkDenomination denomination) {}
    record Plan(List<Piece> pieces, long minor, String fingerprint) {}

    static Plan plan(UUID owner, UUID request, String kind, JsonObject permit) {
        var entries = permit.getAsJsonArray("pieces");
        if (entries == null || entries.isEmpty() || entries.size() > 36) throw new IllegalArgumentException("Invalid Rihla cash plan.");
        var serials = new HashSet<UUID>();
        var pieces = new ArrayList<Piece>();
        long minor = 0;
        for (var entry : entries) {
            var row = entry.getAsJsonObject();
            UUID serial = UUID.fromString(row.get("serial").getAsString());
            if (!serial.toString().equals(row.get("serial").getAsString()) || !serials.add(serial)) {
                throw new IllegalArgumentException("Duplicate or invalid Rihla serial.");
            }
            var denomination = denomination(row.get("denomination").getAsString());
            pieces.add(new Piece(serial, denomination));
            minor += denomination.faceMinor();
        }
        pieces.sort(Comparator.comparing(piece -> piece.serial().toString()));
        String lines = String.join("\n", pieces.stream().map(piece -> piece.serial() + ":" + piece.denomination().id()).toList());
        String fingerprint = ExchangeInventory.hash(kind + "\n" + owner + "\n" + request + "\n" + lines);
        if (!fingerprint.equals(permit.get("fingerprint").getAsString()) || minor != permit.get("amountMinor").getAsLong()) {
            throw new IllegalArgumentException("Invalid Rihla cash checkpoint.");
        }
        return new Plan(List.copyOf(pieces), minor, fingerprint);
    }

    static ItemStack issue(Piece piece) {
        var item = piece.denomination().displayItem();
        var meta = item.getItemMeta();
        var data = meta.getPersistentDataContainer();
        data.remove(DISPLAY);
        data.set(SERIAL, PersistentDataType.STRING, piece.serial().toString());
        data.set(DENOMINATION, PersistentDataType.STRING, piece.denomination().id());
        meta.lore(List.of(net.kyori.adventure.text.Component.text("Mk " + piece.denomination().mark())
            .decoration(net.kyori.adventure.text.format.TextDecoration.ITALIC, false)));
        meta.setMaxStackSize(1);
        item.setItemMeta(meta);
        return item;
    }

    static Piece evidence(ItemStack item) {
        if (item == null || item.getType() != Material.PAPER || item.getAmount() != 1 || !item.hasItemMeta()) return null;
        var data = item.getItemMeta().getPersistentDataContainer();
        if (data.has(DISPLAY)) return null;
        String serial = data.get(SERIAL, PersistentDataType.STRING);
        String id = data.get(DENOMINATION, PersistentDataType.STRING);
        if (serial == null || id == null) return null;
        try {
            UUID decoded = UUID.fromString(serial);
            return decoded.toString().equals(serial) ? new Piece(decoded, denomination(id)) : null;
        } catch (IllegalArgumentException invalid) {
            return null;
        }
    }

    private static DunemarkDenomination denomination(String id) {
        return Arrays.stream(DunemarkDenomination.values())
            .filter(value -> value.isCirculating() && value.id().equals(id))
            .findFirst().orElseThrow(() -> new IllegalArgumentException("Unknown circulating Dunemark denomination."));
    }
}
