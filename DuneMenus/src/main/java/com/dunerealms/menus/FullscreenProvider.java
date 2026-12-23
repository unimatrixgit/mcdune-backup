package com.dunerealms.menus;

import java.util.List;
import java.util.function.IntConsumer;
import org.bukkit.entity.Player;

/** Presentation contract for the supplied painted menu provider. */
public interface FullscreenProvider {
    record Screen(String id, String title, String subtitle, List<Card> cards, List<String> info,
                  org.bukkit.inventory.ItemStack[] contents) {}

    /** Server thread. Call exactly one of select / close later, never inside open(). */
    boolean open(Player viewer, Screen screen, IntConsumer select, Runnable close);
}
