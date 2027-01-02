package com.example.dunerealms;

import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Entity;

/** The actual adult ring/head/teeth model at tiny, stage-specific scales. */
final class MakerSkin {
    private final Entity host;
    private final boolean maker;
    private final SandwormModel model;

    MakerSkin(Entity host, boolean maker, NamespacedKey marker) {
        this.host = host;
        this.maker = maker;
        Location at = host.getLocation();
        Location behind = at.clone().subtract(at.getDirection().setY(0));
        model = new SandwormModel(at, behind, marker, maker ? 0.12 : 0.06);
        model.tick(at);
    }

    boolean isMaker() { return maker; }
    boolean tick() {
        if (!host.isValid() || host.isDead()) { remove(); return false; }
        return model.tick(host.getLocation());
    }
    void remove() { model.removeNow(); }
}
