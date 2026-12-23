package com.dunerealms.notices;

import com.google.inject.Inject;
import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.connection.DisconnectEvent;
import com.velocitypowered.api.event.player.ServerPostConnectEvent;
import com.velocitypowered.api.plugin.Plugin;
import com.velocitypowered.api.proxy.Player;
import com.velocitypowered.api.proxy.ProxyServer;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;

@Plugin(id="dunenotices", name="DuneNotices", version="1.0.0")
public final class DuneNotices {
    private final ProxyServer proxy;
    private final Sessions<Player> sessions = new Sessions<>();
    @Inject public DuneNotices(ProxyServer proxy) { this.proxy = proxy; }

    @Subscribe public void joined(ServerPostConnectEvent event) {
        Player p = event.getPlayer();
        if (p.isActive() && sessions.join(p,event.getPreviousServer()==null,
            p.hasPermission("discordsrv.silentjoin") || p.hasPermission("dunechat.silent")))
            announce(p,true);
    }
    @Subscribe public void left(DisconnectEvent event) {
        Player p = event.getPlayer();
        if (sessions.leave(p)) announce(p,false);
    }
    private void announce(Player player,boolean join) {
        Component notice = Component.text("[Notice] ",NamedTextColor.GOLD)
            .append(Component.text(player.getUsername(),NamedTextColor.WHITE))
            .append(Component.text(join ? " joined DuneRealms." : " left DuneRealms.",NamedTextColor.GRAY));
        for (Player viewer : proxy.getAllPlayers())
            if (viewer!=player && viewer.getCurrentServer().isPresent()) viewer.sendMessage(notice);
    }
}
