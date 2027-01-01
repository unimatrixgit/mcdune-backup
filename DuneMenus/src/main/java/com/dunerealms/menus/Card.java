package com.dunerealms.menus;

import java.util.List;

/** One clickable thing on a menu, in renderer-neutral form (used for Bedrock forms and fullscreen). */
public record Card(int slot, String title, List<String> lore, String material, boolean enabled) {
    public Card(int slot, String title, List<String> lore, String material) {
        this(slot, title, lore, material, true);
    }
}
