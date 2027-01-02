package com.example.duneess;

import org.bukkit.World;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class HomeDimensionRoutesTest {
    @Test void onlyReturnsToTheOwningMainWorld() {
        var sigma = world("sigma_draconis_iv", World.Environment.NORMAL);
        var end = world("sigma_draconis_iv_the_end", World.Environment.THE_END);
        var giedi = world("giedi_prime", World.Environment.NORMAL);
        var nether = world("giedi_prime_nether", World.Environment.NETHER);
        var build = world("lobby_arrakis", World.Environment.NORMAL);
        assertTrue(HomeDimensionRoutes.canReturn(end, sigma));
        assertTrue(HomeDimensionRoutes.canReturn(nether, giedi));
        assertTrue(HomeDimensionRoutes.canReturn(giedi, giedi));
        assertFalse(HomeDimensionRoutes.canReturn(end, giedi));
        assertFalse(HomeDimensionRoutes.canReturn(nether, sigma));
        assertFalse(HomeDimensionRoutes.canReturn(sigma, end));
        assertFalse(HomeDimensionRoutes.canReturn(end, nether));
        assertFalse(HomeDimensionRoutes.canReturn(build, sigma));
        assertFalse(HomeDimensionRoutes.canReturn(end, null));
        assertFalse(HomeDimensionRoutes.canReturn(world("sigma_draconis_iv_the_end", World.Environment.CUSTOM), sigma));
    }

    private static World world(String name, World.Environment environment) {
        var world = mock(World.class);
        when(world.getName()).thenReturn(name);
        when(world.getEnvironment()).thenReturn(environment);
        return world;
    }
}
