package com.dunerealms.jarvis;

import com.destroystokyo.paper.event.server.ServerTickEndEvent;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Set;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.block.Block;
import org.bukkit.block.Furnace;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.inventory.view.FurnaceView;

/** Sends menu indicators without writing to the furnace's native burn and cook counters. */
final class ElectricFurnaceDisplay implements Listener {
    private final FoodWorkshops workshops;
    private final Set<Block> supplied;
    private PacketAccess packets;
    private boolean unavailable;

    ElectricFurnaceDisplay(FoodWorkshops workshops, Set<Block> supplied) {
        this.workshops = workshops;
        this.supplied = supplied;
    }

    @EventHandler
    public void tickEnd(ServerTickEndEvent event) {
        if (unavailable) return;
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (!(player.getOpenInventory() instanceof FurnaceView view)
                || !(view.getTopInventory().getHolder() instanceof Furnace holder)
                || !(holder.getBlock().getState(false) instanceof Furnace furnace)
                || !BatBox.externalConsumer(furnace)) continue;
            try {
                if (packets == null) packets = new PacketAccess(player);
                var arrow = workshops.manualProgress(furnace);
                packets.send(player, supplied.contains(furnace.getBlock()) ? 100 : 0, arrow);
            } catch (ReflectiveOperationException | LinkageError failure) {
                unavailable = true;
                Bukkit.getLogger().log(Level.WARNING, "Could not display DuneTekkit electricity", failure);
                return;
            }
        }
    }

    private static final class PacketAccess {
        private final Method handle;
        private final Field menu;
        private final Field menuId;
        private final Field connection;
        private final Method send;
        private final Constructor<?> propertyPacket;

        PacketAccess(Player player) throws ReflectiveOperationException {
            handle = player.getClass().getMethod("getHandle");
            Class<?> playerType = handle.invoke(player).getClass();
            menu = playerType.getField("containerMenu");
            menuId = menu.getType().getField("containerId");
            connection = playerType.getField("connection");
            send = connection.getType().getMethod("send", Class.forName("net.minecraft.network.protocol.Packet"));
            propertyPacket = Class.forName("net.minecraft.network.protocol.game.ClientboundContainerSetDataPacket")
                .getConstructor(int.class, int.class, int.class);
        }

        void send(Player viewer, int power, FoodWorkshops.ManualProgress arrow) throws ReflectiveOperationException {
            Object player = handle.invoke(viewer);
            int id = menuId.getInt(menu.get(player));
            Object target = connection.get(player);
            send.invoke(target, propertyPacket.newInstance(id, 1, 100));
            send.invoke(target, propertyPacket.newInstance(id, 0, power));
            if (arrow != null) {
                send.invoke(target, propertyPacket.newInstance(id, 3, arrow.duration()));
                send.invoke(target, propertyPacket.newInstance(id, 2, arrow.ticks()));
            }
        }
    }
}
