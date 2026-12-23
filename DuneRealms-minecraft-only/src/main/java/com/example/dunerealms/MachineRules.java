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

    /** Restart-stable UTC hour bucket. A backwards wall clock cannot reset an active cap. */
    record HourlyCap(long since, int used) {
        private static final long HOUR = 3_600_000L;

        HourlyCap {
            if (since < 0 || used < 0) throw new IllegalArgumentException("Invalid stored harvester limit");
        }

        HourlyCap consume(long now, int quantity, int max) {
            if (now < 0 || quantity <= 0 || max <= 0 || quantity > max) return null;
            boolean expired = now >= since && now - since >= HOUR;
            int current = expired ? 0 : used;
            if (current > max - quantity) return null;
            return new HourlyCap(expired ? now : since, current + quantity);
        }
    }

    /** Durable cargo and wear change together only after a confirmed deposit removal. */
    record Cargo(int units, int harvested, HourlyCap cap) {
        static final int SERVICE_LIFE = 600;

        Cargo {
            if (units < 0 || harvested < 0 || harvested > SERVICE_LIFE || cap == null)
                throw new IllegalArgumentException("Invalid stored harvester cargo");
        }

        Cargo load(Harvester spec, int amount, long now) {
            if (amount <= 0 || harvested >= SERVICE_LIFE || amount > spec.capacity() - units) return null;
            HourlyCap next = cap.consume(now, amount, spec.maxPerHour());
            return next == null ? null : new Cargo(units + amount, harvested + 1, next);
        }

        Cargo unload(int amount) {
            if (amount <= 0 || amount > units) throw new IllegalArgumentException("Invalid cargo withdrawal");
            return new Cargo(units - amount, harvested, cap);
        }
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

    /** Immutable, bounded persistent batch inventory. */
    record RefineryStock(int raw, int refined, int water, int progress) {
        static final int CAPACITY = 256;

        RefineryStock {
            if (raw < 0 || raw > CAPACITY || refined < 0 || refined > CAPACITY
                || water < 0 || water > 8 || progress < 0 || progress > 400)
                throw new IllegalArgumentException("Invalid stored refinery contents");
        }

        RefineryStock advance(Refinery recipe, int elapsedTicks) {
            if (elapsedTicks < 0) throw new IllegalArgumentException("Negative elapsed time");
            if (raw < recipe.rawPerBatch()) return new RefineryStock(raw, refined, water, 0);
            if (recipe.refinedPerBatch() > CAPACITY - refined) return this;
            long total = (long) progress + elapsedTicks;
            int batches = (int) Math.min(total / recipe.batchTicks(), Math.min(raw / recipe.rawPerBatch(),
                (CAPACITY - refined) / recipe.refinedPerBatch()));
            int left = raw - batches * recipe.rawPerBatch();
            int output = refined + batches * recipe.refinedPerBatch();
            int storedWater = Math.min(recipe.waterCap(), water + batches * recipe.waterPerBatch());
            int pending = left < recipe.rawPerBatch() ? 0 : (int) Math.min(recipe.batchTicks() - 1,
                total - (long) batches * recipe.batchTicks());
            return new RefineryStock(left, output, storedWater, pending);
        }
    }
}
