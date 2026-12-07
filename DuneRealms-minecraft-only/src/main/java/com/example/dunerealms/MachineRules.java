package com.example.dunerealms;

import java.util.Locale;

/** Pure rules for harvesters and refineries: no Bukkit types, so every number is unit tested. */
final class MachineRules {
    private MachineRules() {}

    enum Type {
        FREMEN, HOUSE, SARDAUKAR;
        static Type parse(String raw) {
            if (raw == null) return null;
            try { return valueOf(raw.trim().toUpperCase(Locale.ROOT)); } catch (IllegalArgumentException ex) { return null; }
        }
        String label() { return name().charAt(0) + name().substring(1).toLowerCase(Locale.ROOT); }
    }

    /** Spice Light is worth a quarter of Melange, so Salusa harvesters work four times as fast to match. */
    static final double LIGHT_VALUE = 0.25;
    static double lightSpeed() { return 1.0 / LIGHT_VALUE; }

    /** vibration: how loud (0 = silent); capacity: raw spice carried; intervalTicks: ticks per deposit; yield: spice per deposit. */
    record Harvester(int vibration, int capacity, int intervalTicks, int yield, int maxPerHour, double speed) {}

    static Harvester harvester(Type type, boolean lightWorld) {
        Harvester base = switch (type) {
            case FREMEN -> new Harvester(1, 64, 200, 1, 120, 0.35);
            case HOUSE -> new Harvester(6, 256, 80, 2, 600, 0.30);
            case SARDAUKAR -> new Harvester(4, 192, 100, 2, 400, 0.30);
        };
        if (!lightWorld) return base;
        return new Harvester(base.vibration(), base.capacity(), Math.max(5, (int) Math.round(base.intervalTicks() / lightSpeed())),
            base.yield(), (int) Math.round(base.maxPerHour() * lightSpeed()), base.speed());
    }

    /** Fremen and House machines work on Arrakis only; Sardaukar machines only on Salusa Secundus, never Arrakis. */
    static boolean allowedIn(Type type, String world, String arrakis, String salusa) {
        if (world == null) return false;
        return type == Type.SARDAUKAR ? world.equalsIgnoreCase(salusa) && !world.equalsIgnoreCase(arrakis) : world.equalsIgnoreCase(arrakis);
    }

    /** Chance per five-second pulse that a machine's noise reaches a worm. */
    static double callChance(int vibration, double multiplier) { return Math.max(0, Math.min(0.5, vibration * 0.002 * multiplier)); }

    /** Rolling hourly output cap. */
    static final class HourlyCap {
        private long windowStart; private int used;
        boolean tryUse(long now, int amount, int max) {
            if (now - windowStart >= 3_600_000L) { windowStart = now; used = 0; }
            if (used + amount > max) return false;
            used += amount; return true;
        }
        int used() { return used; }
    }

    /** Refinery: rawPerBatch raw spice becomes refinedPerBatch refined spice (plus water) every batchTicks. */
    record Refinery(int rawPerBatch, int refinedPerBatch, int batchTicks, int waterPerBatch, int waterCap, int vibration) {}

    static Refinery refinery(Type type) {
        return switch (type) {
            case FREMEN -> new Refinery(4, 1, 400, 1, 8, 1);
            case HOUSE -> new Refinery(4, 2, 200, 0, 0, 6);
            case SARDAUKAR -> new Refinery(4, 1, 300, 0, 0, 4);
        };
    }

    /** Mutable refinery contents with a progress counter. */
    static final class RefineryState {
        int raw, refined, water; double progress;
        /** Advances by {@code ticks}; returns the batches finished. */
        int tick(Refinery spec, int ticks) {
            int done = 0;
            if (raw < spec.rawPerBatch()) { progress = 0; return 0; }
            progress += ticks;
            while (progress >= spec.batchTicks() && raw >= spec.rawPerBatch()) {
                progress -= spec.batchTicks(); raw -= spec.rawPerBatch(); refined += spec.refinedPerBatch(); done++;
                water = Math.min(spec.waterCap(), water + spec.waterPerBatch());
            }
            if (raw < spec.rawPerBatch()) progress = 0;
            return done;
        }
    }
}
