package com.example.dunechat;

import github.scarsz.discordsrv.DiscordSRV;
import github.scarsz.discordsrv.api.Subscribe;
import github.scarsz.discordsrv.api.events.GameChatMessagePreProcessEvent;

/** Leave the existing public relay in place and prevent it from processing private messages. */
public final class DiscordPrivacy implements AutoCloseable {
    private final DuneChat chat;

    DiscordPrivacy(DuneChat chat) {
        this.chat = chat;
        DiscordSRV.api.subscribe(this);
    }

    @Subscribe
    public void beforeRelay(GameChatMessagePreProcessEvent event) {
        if (event.getPlayer() != null && chat.isPrivate(event.getPlayer())) event.setCancelled(true);
    }

    @Override public void close() {
        DiscordSRV.api.unsubscribe(this);
    }
}
