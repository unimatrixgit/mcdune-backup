package com.example.dunelobby;

import java.util.concurrent.CompletableFuture;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;

/** Optional local-world transport. Does not import, load or generate worlds. */
final class BuilderMultiverse {
    private static final String API = "org.mvplugins.multiverse.core.MultiverseCoreApi";
    private static final String MODE = "org.mvplugins.multiverse.core.teleportation.PassengerMode";
    private static final String MODES = MODE + "s";

    static CompletableFuture<Boolean> teleport(Player player, Location destination) {
        var result = new CompletableFuture<Boolean>();
        var plugin = Bukkit.getPluginManager().getPlugin("Multiverse-Core");
        if (plugin == null || !plugin.isEnabled() || destination.getWorld() == null) {
            result.complete(false);
            return result;
        }
        try {
            var loader = plugin.getClass().getClassLoader();
            var api = loader.loadClass(API).getMethod("get").invoke(null);
            var teleporter = api.getClass().getMethod("getSafetyTeleporter").invoke(api);
            var action = teleporter.getClass().getMethod("to", Location.class).invoke(teleporter, destination);
            var actions = action.getClass();
            actions.getMethod("by", CommandSender.class).invoke(action, player);
            actions.getMethod("passengerMode", loader.loadClass(MODE))
                    .invoke(action, loader.loadClass(MODES).getField("DISMOUNT_ALL").get(null));
            var teleport = actions.getMethod("teleport", Entity.class);
            var success = teleport.getReturnType().getMethod("onSuccess", Runnable.class);
            var failure = teleport.getReturnType().getMethod("onFailure", Runnable.class);
            var attempt = teleport.invoke(action, player);
            success.invoke(attempt, (Runnable) () -> result.complete(true));
            failure.invoke(attempt, (Runnable) () -> result.complete(false));
        } catch (ReflectiveOperationException | LinkageError | RuntimeException unavailable) {
            result.complete(false);
        }
        return result;
    }
}
