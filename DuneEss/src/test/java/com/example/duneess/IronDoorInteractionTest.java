package com.example.duneess;

import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Bisected;
import org.bukkit.block.data.type.Door;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class IronDoorInteractionTest {
    private final IronDoorInteraction listener = new IronDoorInteraction();
    private final PlayerInteractEvent event = mock(PlayerInteractEvent.class);
    private final Player player = mock(Player.class);
    private final Block upper = mock(Block.class);
    private final Block lower = mock(Block.class);
    private final Door top = mock(Door.class);
    private final Door bottom = mock(Door.class);
    private final World world = mock(World.class);

    @BeforeEach void door() {
        when(event.getAction()).thenReturn(Action.RIGHT_CLICK_BLOCK);
        when(event.getHand()).thenReturn(EquipmentSlot.HAND);
        when(event.useInteractedBlock()).thenReturn(Event.Result.DEFAULT);
        when(event.getPlayer()).thenReturn(player);
        when(player.getGameMode()).thenReturn(GameMode.SURVIVAL);
        when(upper.getType()).thenReturn(Material.IRON_DOOR);
        when(lower.getType()).thenReturn(Material.IRON_DOOR);
        when(upper.getBlockData()).thenReturn(top);
        when(lower.getBlockData()).thenReturn(bottom);
        when(top.getHalf()).thenReturn(Bisected.Half.TOP);
        when(bottom.getHalf()).thenReturn(Bisected.Half.BOTTOM);
        when(upper.getRelative(BlockFace.DOWN)).thenReturn(lower);
        when(lower.getRelative(BlockFace.UP)).thenReturn(upper);
        when(upper.getWorld()).thenReturn(world);
        when(lower.getWorld()).thenReturn(world);
        when(upper.getLocation()).thenReturn(new Location(world, 1, 2, 1));
        when(lower.getLocation()).thenReturn(new Location(world, 1, 1, 1));
    }

    @Test void topClickOpensBothHalvesWithoutChangingPower() {
        when(event.getClickedBlock()).thenReturn(upper);
        listener.interact(event);
        verify(top).setOpen(true);
        verify(bottom).setOpen(true);
        verify(top, never()).setPowered(anyBoolean());
        verify(bottom, never()).setPowered(anyBoolean());
        verify(upper).setBlockData(top, false);
        verify(lower).setBlockData(bottom, false);
        verify(world).playSound(any(Location.class), eq("minecraft:block.iron_door.open"), eq(SoundCategory.BLOCKS), eq(1f), eq(1f));
        verify(event).setUseItemInHand(Event.Result.DENY);
    }

    @Test void bottomClickClosesBothHalves() {
        when(event.getClickedBlock()).thenReturn(lower);
        when(bottom.isOpen()).thenReturn(true);
        listener.interact(event);
        verify(top).setOpen(false);
        verify(bottom).setOpen(false);
        verify(world).playSound(any(Location.class), eq("minecraft:block.iron_door.close"), eq(SoundCategory.BLOCKS), eq(1f), eq(1f));
    }

    @Test void protectedAndOffHandClicksNeverToggle() {
        when(event.getClickedBlock()).thenReturn(upper);
        when(event.useInteractedBlock()).thenReturn(Event.Result.DENY);
        listener.interact(event);
        when(event.useInteractedBlock()).thenReturn(Event.Result.DEFAULT);
        when(event.getHand()).thenReturn(EquipmentSlot.OFF_HAND);
        listener.interact(event);
        verifyNoInteractions(top, bottom, world);
    }
}
