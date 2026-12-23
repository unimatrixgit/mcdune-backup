package com.example.dunechest;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import java.util.IdentityHashMap;
import java.util.Map;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.Test;

class BoxingMachineTest {
    private final Map<ItemStack,String> ids = new IdentityHashMap<>();
    private ItemStack stack(String name, int count) {
        var item = mock(ItemStack.class);
        ids.put(item, name);
        when(item.getAmount()).thenReturn(count);
        when(item.getMaxStackSize()).thenReturn(64);
        when(item.isSimilar(any(ItemStack.class))).thenAnswer(inv -> name.equals(ids.get(inv.getArgument(0))));
        when(item.asQuantity(anyInt())).thenAnswer(inv -> stack(name, inv.getArgument(0)));
        return item;
    }

    private String key(ItemStack item) { return ids.get(item).split("/")[0]; }

    @Test void buriedOutputMovesToFrontWithoutReplacingInput() {
        var berries = stack("berry", 8);
        var crate = stack("box", 3);
        var slots = new ItemStack[]{berries, null, crate};
        assertTrue(BoxingMachine.prioritize(slots, crate::isSimilar));
        assertSame(crate, slots[0]);
        assertSame(berries, slots[2]);
        assertFalse(BoxingMachine.prioritize(slots, crate::isSimilar));
    }

    @Test void noRecipeDoesNotInspectInventory() {
        assertNull(BoxingMachine.plan(new ItemStack[]{stack("berry", 20)}, null,
            s -> fail("idle scan"), s -> fail("idle output")));
    }

    @Test void exactMetadataAndSelectedRecipeOnly() {
        var contents = new ItemStack[]{stack("tomato", 32), stack("berry/Caladan", 11), stack("berry/Kaitain", 8), null};
        assertEquals(11, BoxingMachine.batch(contents, "berry", this::key).count());
        assertNull(BoxingMachine.plan(contents, "berry", this::key, s -> fail("wrong grade")));
        contents[3] = stack("berry/Kaitain", 8);
        var next = BoxingMachine.plan(contents, "berry", this::key, s -> stack("box/" + ids.get(s), 1));
        assertEquals("box/berry/Kaitain", ids.get(next[0]));
        assertSame(contents[0], next[2]);
        assertSame(contents[1], next[1]);
        assertNull(next[3]);
        assertEquals(8, contents[3].getAmount());
    }

    @Test void singleServingsAndFullBuffer() {
        var slots = new ItemStack[16];
        java.util.Arrays.setAll(slots, i -> stack("stew", 1));
        var after = BoxingMachine.plan(slots, "stew", this::key, s -> stack("box", 1));
        assertEquals("box", ids.get(after[0]));
        assertEquals(1, java.util.Arrays.stream(after).filter(java.util.Objects::nonNull).count());
        var full = new ItemStack[]{stack("nuts", 64), stack("other", 64)};
        assertNull(BoxingMachine.plan(full, "nuts", this::key, s -> stack("box", 1)));
        assertEquals(64, full[0].getAmount());
    }
}
