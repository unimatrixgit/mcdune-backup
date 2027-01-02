package com.dunerealms.menus;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;

/** A private native-client copy action; never submits or redeems a voucher. */
final class RiaClipboard {
    private RiaClipboard() {}

    static Component message(String reference) {
        String complete=RiaReference.normalize(reference);
        if(complete==null)throw new IllegalArgumentException("A complete RIA reference is required");
        return Component.text("RIA ID: ",NamedTextColor.GOLD)
                .append(Component.text(complete,NamedTextColor.AQUA))
                .clickEvent(ClickEvent.copyToClipboard(complete))
                .hoverEvent(HoverEvent.showText(Component.text("Click to copy the complete RIA ID")));
    }
}
