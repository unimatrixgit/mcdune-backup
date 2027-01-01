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

    @Test void sweepCombinesWorldsButKeepsDifferentCargoAndOverflow() {
        var untouched = stack("other", 1);
        ItemStack[] slots = {stack("stone/a", 50), stack("cobble/a", 8), stack("stone/b", 20), untouched, stack("cobble/b", 10)};
        assertTrue(FreighterStacks.merge(slots, i -> i == untouched ? null : stack(key(i), i.getAmount())));
        assertEquals(64, slots[0].getAmount());
        assertEquals(18, slots[1].getAmount());
        assertEquals(6, slots[2].getAmount());
        assertSame(untouched, slots[3]);
        assertNull(slots[4]);
        assertFalse(FreighterStacks.merge(slots, i -> i == untouched ? null : i));
    }

    @Test void lockedPrismarineDoesNotSwitchAndFailedStampLeavesInputs() {
        var input = stack("shard", 9);
        var slots = new ItemStack[]{input, null};
        var result = IngotPress.plan(slots, item -> org.bukkit.Material.PRISMARINE,
            type -> stack(type.name(), 1), false);
        assertEquals("PRISMARINE", key(result[0]));
        assertEquals(5, result[1].getAmount());
        assertNull(IngotPress.plan(slots, item -> org.bukkit.Material.PRISMARINE, type -> null, false));
        assertEquals(9, input.getAmount());
    }

    @Test void pressRatiosAndByproducts() {
        for (String row : new String[]{"GRAVEL 4 2","BRICKS 4 1","RESIN_BRICKS 4 1","RESIN_BLOCK 9 1",
                "HAY_BLOCK 9 1","DRIED_KELP_BLOCK 9 1","PURPUR_BLOCK 4 4","HONEY_BLOCK 4 1",
                "PRISMARINE 4 1","PRISMARINE 9 1","COAL_BLOCK 9 1"}) {
            var args = row.split(" ");
            var block = org.bukkit.Material.valueOf(args[0]);
            int amount = Integer.parseInt(args[1]);
            var in = stack("material", amount);
            var result = IngotPress.plan(new ItemStack[]{in, null}, i -> block, t -> stack(t.name(), 1));
            assertNotNull(result, row);
            assertEquals(amount, in.getAmount());
            assertEquals(Integer.parseInt(args[2]), result[0].getAmount());
            assertEquals(row.equals("PRISMARINE 9 1") ? "PRISMARINE_BRICKS" : args[0], key(result[0]));
            if (block == org.bukkit.Material.HONEY_BLOCK) {
                assertEquals(4, result[1].getAmount());
                assertEquals("GLASS_BOTTLE", key(result[1]));
                assertNull(IngotPress.plan(new ItemStack[]{in}, i -> block, t -> stack(t.name(), 1)));
            }
        }
    }

    private String key(ItemStack item) { return ids.get(item).split("/")[0]; }

    private ItemStack[] press(ItemStack... slots) {
        return IngotPress.plan(slots, item -> "iron".equals(key(item)) ? org.bukkit.Material.IRON_BLOCK : null,
            type -> stack("block", 1));
    }

    @Test void pressCombinesMatchingStacksWithoutMutatingSource() {
        var input = stack("iron", 6);
        var next = press(stack("other", 32), input, stack("iron", 4), null);
        assertEquals("block", key(next[0]));
        assertEquals(1, next[0].getAmount());
        assertEquals(6, input.getAmount());
        assertEquals(34, java.util.Arrays.stream(next).filter(java.util.Objects::nonNull).mapToInt(ItemStack::getAmount).sum());
    }

    @Test void pressSkipsIncompleteMixedOrBlockedBatches() {
        assertNull(press(stack("iron", 8), null));
        assertNull(press(stack("iron/a", 5), stack("iron/b", 4), null));
        assertNull(press(stack("iron", 10), stack("other", 64)));
        assertNotNull(press(stack("iron", 9)));
    }

    @Test void buriedOutputMovesToFrontWithoutReplacingInput() {
        var berries = stack("berry", 8);
        var crate = stack("box", 3);
        var slots = new ItemStack[]{berries, null, crate};
        assertTrue(BoxingMachine.prioritize(slots, crate::isSimilar));
        assertSame(crate, slots[0]);
        assertSame(berries, slots[2]);
        assertFalse(BoxingMachine.prioritize(slots, crate::isSimilar));
    }

    @Test void automaticAndLockedHopperInputs() {
        assertTrue(BoxingMachine.accepts(null,"minecraft:dirt"));
        assertTrue(BoxingMachine.accepts(null,"regional:tomato"));
        assertFalse(BoxingMachine.accepts(null,null));
        assertFalse(BoxingMachine.accepts("minecraft:stone","minecraft:dirt"));
        assertTrue(BoxingMachine.accepts("minecraft:stone","minecraft:stone"));
    }

    @Test void autoSkipsPartialPalletAndPacksFirstCompleteFood() {
        var slots = new ItemStack[]{stack("minecraft:dirt",63),stack("regional:tomato",16)};
        var result = BoxingMachine.plan(slots, null, this::key, item -> {
            assertEquals("regional:tomato", key(item));
            return stack("crate",1);
        });
        assertNotNull(result);
        assertEquals("crate", key(result[0]));
        assertEquals(63, result[1].getAmount());
    }

    @Test void autoPalletBoundaries() {
        for (String id : new String[]{"minecraft:stone","minecraft:spruce_log","minecraft:dirt"}) {
            var slots = new ItemStack[]{stack(id, 32),stack(id, 31)};
            assertNull(BoxingMachine.plan(slots,null,this::key, item -> fail("short")));
            slots[1] = stack(id, 32);
            var result = BoxingMachine.plan(slots,null,this::key,item -> stack("pallet",1));
            assertNotNull(result);
            assertEquals("pallet",key(result[0]));
            assertNull(result[1]);
        }
        for (String id : new String[]{"minecraft:lapis_block","minecraft:emerald_block","item:tin_block"}) {
            var slots = new ItemStack[]{stack(id, 17),null};
            var result = BoxingMachine.plan(slots,null,this::key,item -> stack("pallet",1));
            assertNotNull(result);
            assertEquals(1,result[1].getAmount());
            assertEquals(id,key(result[1]));
        }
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
