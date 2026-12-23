package com.example.dunechest;

import static org.junit.jupiter.api.Assertions.*;

import org.bukkit.Material;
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
        assertTrue(Livestock.acceptsFood("cow", Material.WHEAT, null, () -> true));
        assertFalse(Livestock.acceptsFood("cow", Material.CARROT, null, () -> false));
        assertFalse(Livestock.acceptsFood("cow", Material.WHEAT, "enchanted_wheat", () -> true), "custom items are not plain food");
    }

    @Test void customAnimalsTakeOnlyTheirOwnFood() {
        assertFalse(Livestock.acceptsFood("jerboa", Material.CARROT, null, () -> true), "jerboa need refined spice, not carrots");
        assertTrue(Livestock.acceptsFood("jerboa", Material.SLIME_BALL, "refined_spice", () -> false));
        assertTrue(Livestock.acceptsFood("ordos_deer", Material.SWEET_BERRIES, null, () -> false));
        assertFalse(Livestock.acceptsFood("ordos_deer", Material.GOLDEN_CARROT, null, () -> true));
        assertTrue(Livestock.acceptsFood("tiny_worm", Material.MUSHROOM_STEW, "jerboa_stew", () -> false));
        assertFalse(Livestock.acceptsFood("tiny_worm", Material.BONE, null, () -> true));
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
