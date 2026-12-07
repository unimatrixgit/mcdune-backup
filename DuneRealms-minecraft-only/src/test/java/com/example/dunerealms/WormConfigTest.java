package com.example.dunerealms;

import static org.junit.jupiter.api.Assertions.*;
import java.io.InputStreamReader;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

class WormConfigTest {
    private YamlConfiguration config() {
        var in = getClass().getResourceAsStream("/config.yml");
        assertNotNull(in);
        return YamlConfiguration.loadConfiguration(new InputStreamReader(in));
    }

    @Test void wormsAreNotCappedByDefault() { assertEquals(0, config().getInt("sandworms.max-per-world")); }

    @Test void shippedLifeCycleTimingIsValid() {
        var c = config();
        var t = WormLifeCycle.Timing.ofHours(c.getDouble("sandworms.life.sandtrout-hours"), c.getDouble("sandworms.life.little-maker-hours"),
            c.getDouble("sandworms.life.growth-days"), c.getDouble("sandworms.life.lifespan-days"));
        assertEquals(WormLifeCycle.Timing.defaults(), t);
    }

    @Test void bloomAndVibrationDefaultsArePresent() {
        var c = config();
        assertTrue(c.getDouble("sandworms.blooms.survival-chance") > 0 && c.getDouble("sandworms.blooms.survival-chance") <= 1);
        assertTrue(c.getBoolean("sandworms.vibration.enabled"));
        assertTrue(c.getDouble("sandworms.vibration.threshold") > 10);
        assertNotNull(org.bukkit.Material.matchMaterial(c.getString("sandworms.blooms.makers-spice-block")));
    }
}
