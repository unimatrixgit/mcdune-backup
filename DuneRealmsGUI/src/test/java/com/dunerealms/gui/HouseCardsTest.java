package com.dunerealms.gui;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class HouseCardsTest {
    @Test void cardRendererReceivesFiveChoicesAndFallbackAloneExpandsHitAreas() {
        Map<Integer, ItemStack> items = new HashMap<>();
        Map<Integer, Runnable> actions = new HashMap<>();
        Inventory inventory = (Inventory) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{Inventory.class}, (proxy, method, args) -> switch (method.getName()) {
                    case "getItem" -> items.get((Integer) args[0]);
                    case "setItem" -> items.put((Integer) args[0], (ItemStack) args[1]);
                    default -> throw new UnsupportedOperationException(method.getName());
                });
        for (int centre : DuneGUI.CENTRES) {
            items.put(centre, new Icon());
            actions.put(centre, () -> {});
        }
        actions.put(45, () -> {});
        actions.put(49, () -> {});

        assertTrue(DuneGUI.presentHouseCards(inventory, actions, () -> {
            assertEquals(5, items.size());
            return true;
        }));
        assertEquals(5, items.size());
        Runnable firstHouse = actions.get(DuneGUI.CENTRES[0]);
        assertFalse(DuneGUI.presentHouseCards(inventory, actions, () -> {
            assertEquals(5, items.size());
            return false;
        }));
        assertEquals(39, items.size());
        assertSame(firstHouse, actions.get(DuneGUI.CENTRES[0] - 10));
        assertSame(actions.get(49), actions.get(48));
        assertFalse(actions.containsKey(52));
    }

    private static final class Icon extends ItemStack {
        @Override public ItemStack clone() { return new Icon(); }
    }
}
