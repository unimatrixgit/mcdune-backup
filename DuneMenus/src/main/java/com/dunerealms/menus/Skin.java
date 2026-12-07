package com.dunerealms.menus;

import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Sound;

/** Title colour and sounds per function. The LAYOUT is owned by each menu class, so no two functions look alike. */
record Skin(TextColor color, Sound open, Sound click) {
    static final Skin GOLD     = of("#D4AD5A", Sound.BLOCK_ENDER_CHEST_OPEN, Sound.UI_BUTTON_CLICK);
    static final Skin TRAVEL   = of("#7FD6E8", Sound.ITEM_LODESTONE_COMPASS_LOCK, Sound.BLOCK_AMETHYST_BLOCK_CHIME);
    static final Skin MARKET   = of("#F2C94C", Sound.ENTITY_VILLAGER_TRADE, Sound.BLOCK_NOTE_BLOCK_CHIME);
    static final Skin CLAN     = of("#4FBF8A", Sound.BLOCK_BELL_USE, Sound.ITEM_ARMOR_EQUIP_IRON);
    static final Skin COMPANY  = of("#5CC8D6", Sound.BLOCK_BARREL_OPEN, Sound.ITEM_ARMOR_EQUIP_GOLD);
    static final Skin QUEST    = of("#9FC27A", Sound.ITEM_BOOK_PAGE_TURN, Sound.UI_BUTTON_CLICK);
    static final Skin SPICE    = of("#E07B2E", Sound.BLOCK_SAND_PLACE, Sound.BLOCK_AMETHYST_BLOCK_CHIME);
    static final Skin WAR      = of("#D2584A", Sound.EVENT_RAID_HORN, Sound.ITEM_ARMOR_EQUIP_CHAIN);
    static final Skin POLITICS = of("#B07CE8", Sound.ITEM_BOOK_PAGE_TURN, Sound.BLOCK_NOTE_BLOCK_BELL);
    static final Skin HOUSE    = of("#EED49A", Sound.BLOCK_BEACON_ACTIVATE, Sound.UI_BUTTON_CLICK);
    static final Skin FORGE    = of("#7FB2D9", Sound.BLOCK_ANVIL_USE, Sound.BLOCK_SMITHING_TABLE_USE);

    private static Skin of(String hex, Sound open, Sound click) { return new Skin(TextColor.fromHexString(hex), open, click); }
}
