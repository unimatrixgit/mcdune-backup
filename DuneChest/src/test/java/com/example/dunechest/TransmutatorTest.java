package com.example.dunechest;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.Test;

class TransmutatorTest {
    private final Map<ItemStack,String> tags = new IdentityHashMap<>();
    private ItemStack stack(String name, int count) {
        var item = mock(ItemStack.class);
        tags.put(item, name);
        when(item.getAmount()).thenReturn(count);
        when(item.getMaxStackSize()).thenReturn(64);
        when(item.isSimilar(any(ItemStack.class))).thenAnswer(inv -> name.equals(tags.get(inv.getArgument(0))));
        when(item.asQuantity(anyInt())).thenAnswer(inv -> stack(name, inv.getArgument(0)));
        return item;
    }

    @Test void exactTagsMergeAndPowerIsBounded() {
        var slots = new ItemStack[27];
        slots[0] = stack("berry/remote/A", 64);
        slots[18] = stack("berry/local/B", 13);
        slots[19] = stack("berry/local/A", 5);
        var used = new AtomicInteger();
        var next = Transmutator.plan(slots, s -> stack("berry/local/A", s.getAmount()), ticks -> {
            assertTrue(ticks <= 200);
            used.addAndGet(ticks);
            return true;
        });
        assertEquals(1280,used.get());
        assertNull(next[0]);
        assertSame(slots[18], next[18]);
        assertEquals(64,next[19].getAmount());
        assertEquals(5,next[20].getAmount());
        assertEquals(64,slots[0].getAmount());
        assertNull(Transmutator.plan(next,s -> fail("output should be ignored"),t -> fail()));
    }

    @Test void fullOutputAndNoPowerLeaveInputAlone() {
        var slots = new ItemStack[27];
        slots[0] = stack("remote", 9);
        for (int i=18;i<27;i++) slots[i]=stack("other",64);
        assertNull(Transmutator.plan(slots,s -> stack("local",9), t -> fail("no room")));
        slots[20] = stack("local",62);
        assertNull(Transmutator.plan(slots,s -> stack("local",9), t -> false));
        var after = Transmutator.plan(slots,s -> stack("local",9), t -> t==40);
        assertEquals(7,after[0].getAmount());
        assertEquals(64,after[20].getAmount());
        assertEquals(9,slots[0].getAmount());
    }

    @Test void alreadyLocalPassesOnlyOnce() {
        var slots = new ItemStack[27];
        slots[1] = stack("local",3);
        var next = Transmutator.plan(slots,s -> stack("local",3), t -> fail());
        assertNull(next[1]);
        assertEquals(3,next[18].getAmount());
    }
}
