package com.dunerealms.jarvis;

import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemRarity;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

/** Catalogue and display items. A custody receipt must establish authenticity and redeemable value. */
public enum DunemarkDenomination {
    COIN_001("coin_001", "0.01 DM", "Red copper", 1, 1, ItemRarity.COMMON),
    COIN_002("coin_002", "0.02 DM", "Dark bronze", 2, 1, ItemRarity.COMMON),
    COIN_005("coin_005", "0.05 DM", "Yellow brass", 5, 1, ItemRarity.COMMON),
    COIN_010("coin_010", "0.10 DM", "Silver-grey nickel", 10, 1, ItemRarity.COMMON),
    COIN_020("coin_020", "0.20 DM", "Golden alloy", 20, 1, ItemRarity.COMMON),
    COIN_050("coin_050", "0.50 DM", "Silver ring · brass centre", 50, 1, ItemRarity.COMMON),
    COIN_1DM("coin_1dm", "1 DM", "Dark nickel", 100, 1, ItemRarity.COMMON),
    COIN_2DM("coin_2dm", "2 DM", "Copper ring · silver centre", 200, 1, ItemRarity.COMMON),
    NOTE_5("note_5", "5 DM", "Chani", 500, 2, ItemRarity.COMMON),
    NOTE_10("note_10", "10 DM", "Stilgar", 1000, 3, ItemRarity.COMMON),
    NOTE_20("note_20", "20 DM", "Gurney Halleck", 2000, 4, ItemRarity.UNCOMMON),
    NOTE_50("note_50", "50 DM", "Duncan Idaho", 5000, 5, ItemRarity.UNCOMMON),
    NOTE_100("note_100", "100 DM", "Lady Jessica", 10000, 6, ItemRarity.RARE),
    NOTE_200("note_200", "200 DM", "Princess Irulan", 20000, 7, ItemRarity.RARE),
    NOTE_500("note_500", "500 DM", "Duke Leto Atreides", 50000, 8, ItemRarity.RARE),
    NOTE_1000("note_1000", "1,000 DM", "Paul Atreides", 100000, 9, ItemRarity.EPIC),
    NOTE_5000("note_5000", "5,000 DM", "Leto II", 500000, 10, ItemRarity.EPIC),
    COIN_SILVER("coin_1dm_silver", "1 DM · Silver", "Order of the Crysknife", 100, 1, ItemRarity.COMMON),
    COIN_GOLD("coin_1dm_gold", "1 DM · Gold", "Order of the Crysknife", 100, 1, ItemRarity.COMMON),
    NOTE_ZERO_LETO("note_0_leto", "0 DM", "In the search for Leto II", 0, 1, ItemRarity.COMMON),
    NOTE_ZERO_HOUSE("note_0_house", "0 DM", "House Unimatrix-Artreides", 0, 1, ItemRarity.COMMON);

    private static final NamespacedKey DISPLAY = new NamespacedKey("dunerealms", "dunemark_display");
    private final String id;
    private final String label;
    private final String design;
    private final long faceMinor;
    private final int mark;
    private final ItemRarity rarity;

    DunemarkDenomination(String id, String label, String design, long faceMinor, int mark, ItemRarity rarity) {
        this.id = id;
        this.label = label;
        this.design = design;
        this.faceMinor = faceMinor;
        this.mark = mark;
        this.rarity = rarity;
    }

    public String id() { return id; }
    public long faceMinor() { return faceMinor; }
    public int mark() { return mark; }
    public ItemRarity rarity() { return rarity; }

    public boolean isCirculating() {
        return this != COIN_SILVER && this != COIN_GOLD && faceMinor > 0;
    }

    public ItemStack displayItem() {
        var item = new ItemStack(Material.PAPER);
        var meta = item.getItemMeta();
        meta.setItemModel(new NamespacedKey("dunerealms", "currency/" + id));
        meta.setRarity(rarity);
        meta.displayName(Component.text(label + " · " + design).decoration(TextDecoration.ITALIC, false));
        meta.lore(List.of(Component.text("Mk " + mark + " · Collection display", NamedTextColor.GRAY)
            .decoration(TextDecoration.ITALIC, false)));
        meta.getPersistentDataContainer().set(DISPLAY, PersistentDataType.STRING, id);
        item.setItemMeta(meta);
        return item;
    }
}
