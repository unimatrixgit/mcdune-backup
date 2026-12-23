package com.example.duneess;

import org.bukkit.Server;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.mockito.Mockito.*;

class DuneCommandsTest {
    @Test void forwardsNamespacedCommandsWithOriginalSenderAndArguments() {
        var plugin = mock(DuneEss.class);
        var server = mock(Server.class);
        var root = mock(PluginCommand.class);
        var sender = mock(CommandSender.class);
        var enabledPlugin = mock(Plugin.class);
        when(plugin.getServer()).thenReturn(server);
        when(plugin.getCommand("dune")).thenReturn(root);
        when(enabledPlugin.isEnabled()).thenReturn(true);
        var invite = destination(server, enabledPlugin, "jarvistranslator:invite");
        var pay = destination(server, enabledPlugin, "jarvistranslator:pay");
        var home = destination(server, enabledPlugin, "duneess:home");
        var house = destination(server, enabledPlugin, "dunerealmsgui:house");
        var core = destination(server, enabledPlugin, "dunecore:dune");

        DuneCommands.register(plugin);
        var executor = ArgumentCaptor.forClass(CommandExecutor.class);
        verify(root).setExecutor(executor.capture());
        var router = executor.getValue();
        router.onCommand(sender, root, "dune", new String[]{"clan", "invite", "Yooshi"});
        router.onCommand(sender, root, "dune", new String[]{"pay", "Yooshi", "12.50", "for", "storage"});
        router.onCommand(sender, root, "dune", new String[]{"home", "sietch"});
        router.onCommand(sender, root, "dune", new String[]{"faction"});
        router.onCommand(sender, root, "dune", new String[]{"summon", "sandworm"});

        verify(invite).execute(sender, "dune clan invite", new String[]{"Yooshi"});
        verify(pay).execute(sender, "dune pay", new String[]{"Yooshi", "12.50", "for", "storage"});
        verify(home).execute(sender, "dune home", new String[]{"sietch"});
        verify(house).execute(sender, "dune faction", new String[0]);
        verify(core).execute(sender, "dune", new String[]{"summon", "sandworm"});
        verify(server, never()).getPluginCommand("invite");
    }

    private PluginCommand destination(Server server, Plugin plugin, String name) {
        var command = mock(PluginCommand.class);
        when(command.getPlugin()).thenReturn(plugin);
        when(server.getPluginCommand(name)).thenReturn(command);
        return command;
    }
}
