package com.example.dunechest;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import org.bukkit.Material;
import org.bukkit.entity.Animals;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.Test;

class LivestockTest {
    @Test void breederStopsAtThirtyTwoCountingPairsAlreadyInLove() {
        assertTrue(Livestock.breedAllowed(0, 0));
        assertTrue(Livestock.breedAllowed(31, 0));
        assertFalse(Livestock.breedAllowed(32, 0));
        assertFalse(Livestock.breedAllowed(40, 0));
        assertFalse(Livestock.breedAllowed(30, 4), "two pairs in love will add two babies");
        assertTrue(Livestock.breedAllowed(29, 4));
    }

    @Test void butcherNeverLeavesFewerThanSixteen() {
        assertFalse(Livestock.butcherAllowed(0));
        assertFalse(Livestock.butcherAllowed(16));
        assertTrue(Livestock.butcherAllowed(17));
        assertTrue(Livestock.butcherAllowed(32));
    }

    @Test void sandtroutBreederIsRestrictedToWormPlanets() {
        assertTrue(Livestock.wormPlanet("arrakis"));
        assertTrue(Livestock.wormPlanet("salusa_secundus"));
        assertFalse(Livestock.wormPlanet("caladan"));
        assertFalse(Livestock.wormPlanet("world"));
    }

    @Test void vanillaFoodIsAskedOfTheAnimalAndPlainOnly() {
        var cow = mock(Animals.class);
        when(cow.isBreedItem(any(ItemStack.class))).thenAnswer(call -> ((ItemStack) call.getArgument(0)).getType() == Material.WHEAT);
        assertTrue(Livestock.accepts("cow", cow, new ItemStack(Material.WHEAT)));
        assertFalse(Livestock.accepts("cow", cow, new ItemStack(Material.CARROT)));
        assertFalse(Livestock.accepts("cow", cow, null));
        assertFalse(Livestock.accepts("cow", cow, new ItemStack(Material.AIR)));
    }

    @Test void customAnimalsTakeOnlyTheirOwnFood() {
        var rabbit = mock(Animals.class);
        when(rabbit.isBreedItem(any(ItemStack.class))).thenReturn(true);
        assertFalse(Livestock.accepts("jerboa", rabbit, new ItemStack(Material.CARROT)), "jerboa need refined spice, not carrots");
        assertTrue(Livestock.accepts("ordos_deer", rabbit, new ItemStack(Material.SWEET_BERRIES)));
        assertFalse(Livestock.accepts("ordos_deer", rabbit, new ItemStack(Material.GOLDEN_CARROT)));
        assertFalse(Livestock.accepts("tiny_worm", rabbit, new ItemStack(Material.BONE)));
    }

    @Test void everyMachineHasItsOwnModelAndIdentity() {
        var ids = new java.util.HashSet<String>();
        for (var kind : Livestock.Kind.values()) {
            assertTrue(ids.add(kind.id));
            assertEquals("tekkit/" + kind.id, kind.model().getKey());
            assertSame(kind, Livestock.Kind.of(kind.id));
        }
        assertEquals(4, ids.size());
        assertTrue(Livestock.Kind.TROUT.power > Livestock.Kind.BREEDER.power, "the trout breeder is the expensive one to run");
    }
}
