package com.example.dunerealms;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Map;
import org.bukkit.Location;

/** Keeps the retained Arrakis and relocated Salusa worm engines separate. */
final class MachineWormLinks {
    private final DuneCore core;
    private final Field arrakis;
    private final Field activeSalusa;
    private final Field salusaWorms;
    private final Method lure;
    private final Method nearest;
    private final Method surface;

    MachineWormLinks(DuneCore core, boolean salusa) throws ReflectiveOperationException {
        this.core = core;
        Class<?> engine;
        if (salusa) {
            var owner = core.getClass().getClassLoader().loadClass("com.example.dunerealms.SalusaV2SalusaWorms");
            activeSalusa = field(owner, "ACTIVE");
            salusaWorms = field(owner, "worms");
            arrakis = null;
            engine = salusaWorms.getType();
        } else {
            arrakis = field(core.getClass(), "sandwormMobs");
            activeSalusa = null;
            salusaWorms = null;
            engine = arrakis.getType();
        }
        lure = engine.getDeclaredMethod("lure", Location.class, double.class);
        nearest = engine.getDeclaredMethod("nearestWorm", Location.class);
        surface = engine.getDeclaredMethod("surfaceNear", Location.class, double.class);
    }

    private static Field field(Class<?> owner, String name) throws ReflectiveOperationException {
        var result = owner.getDeclaredField(name);
        if (!result.trySetAccessible()) throw new IllegalAccessException(name);
        return result;
    }

    private Object engine(Location source) throws IllegalAccessException {
        if (arrakis != null) return source.getWorld().getName().equals("arrakis") ? arrakis.get(core) : null;
        if (!source.getWorld().getName().equals("salusa_secundus")) return null;
        var controller = ((Map<?, ?>) activeSalusa.get(null)).get(core);
        return controller == null ? null : salusaWorms.get(controller);
    }

    boolean closeEnough(Location source, double range) throws ReflectiveOperationException {
        var engine = engine(source);
        return engine != null && ((Number) nearest.invoke(engine, source)).doubleValue() <= range;
    }

    void attract(Location source, double range) throws ReflectiveOperationException {
        var engine = engine(source);
        if (engine == null) return;
        lure.invoke(engine, source, range);
        surface.invoke(engine, source, Math.min(12.0, range));
    }
}
