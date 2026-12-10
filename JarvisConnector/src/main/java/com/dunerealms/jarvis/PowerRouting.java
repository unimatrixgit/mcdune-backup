package com.dunerealms.jarvis;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * Pure rules for how power moves, written like Tekkit Classic's BatBox and MFE: cables conduct in both directions,
 * and every block that stores or relays power takes it in on every side except its front and gives it out only
 * through its front. Generators give out on every side and machines take in on every side. The world is reached
 * through {@link Layout}, so the rules can be tested without a server.
 */
final class PowerRouting {
    static final int SEGMENT_LIMIT = 20;

    enum Dir {
        NORTH, EAST, SOUTH, WEST, UP, DOWN;

        Dir opposite() {
            return switch (this) {
                case NORTH -> SOUTH;
                case SOUTH -> NORTH;
                case EAST -> WEST;
                case WEST -> EAST;
                case UP -> DOWN;
                case DOWN -> UP;
            };
        }
    }

    enum Kind {
        NONE,
        CABLE,      // conducts both ways, 20 per segment
        SOURCE,     // generator: gives out on every side
        BUFFER,     // BatBox or power storage: takes in on every side but the front, gives out at the front
        RELAY,      // transformer: a buffer that also starts a new cable segment at its front
        CONSUMER    // machine: takes in on every side
    }

    interface Layout<T> {
        Kind kind(T node);

        /** Marked output side of a BUFFER or RELAY, or null when every side takes in and gives out. */
        Dir front(T node);

        T step(T node, Dir dir);

        boolean loaded(T node);
    }

    private static <T> boolean takesIn(Layout<T> layout, T node, Dir entered) {
        var front = layout.front(node);
        return front == null || front != entered;
    }

    private static <T> boolean givesOut(Layout<T> layout, T node, Dir entered) {
        var front = layout.front(node);
        return front == null || front == entered;
    }

    private record Step<T>(T node, int bars, boolean relay) {}

    private PowerRouting() {}

    /** Every machine, store or relay that the power leaving {@code origin} can reach. */
    static <T> Set<T> downstream(Layout<T> layout, T origin) {
        var reached = new LinkedHashSet<T>();
        var best = new HashMap<T, Integer>();
        var queue = new ArrayDeque<Step<T>>();
        switch (layout.kind(origin)) {
            case SOURCE -> {
                for (var dir : Dir.values()) enterDown(layout, origin, dir, 0, reached, best, queue);
            }
            case BUFFER, RELAY -> {
                var front = layout.front(origin);
                if (front != null) enterDown(layout, origin, front, 0, reached, best, queue);
                else for (var dir : Dir.values()) enterDown(layout, origin, dir, 0, reached, best, queue);
            }
            default -> { }
        }
        while (!queue.isEmpty()) {
            var step = queue.removeFirst();
            if (best.getOrDefault(step.node(), Integer.MAX_VALUE) < step.bars()) continue;
            if (step.relay() && layout.front(step.node()) != null) {
                enterDown(layout, step.node(), layout.front(step.node()), 0, reached, best, queue);
            } else if (step.relay()) {
                for (var dir : Dir.values()) enterDown(layout, step.node(), dir, 0, reached, best, queue);
            } else {
                for (var dir : Dir.values()) enterDown(layout, step.node(), dir, step.bars(), reached, best, queue);
            }
        }
        reached.remove(origin);
        return reached;
    }

    private static <T> void enterDown(Layout<T> layout, T from, Dir dir, int bars, Set<T> reached,
                                      Map<T, Integer> best, ArrayDeque<Step<T>> queue) {
        var next = layout.step(from, dir);
        if (next == null || !layout.loaded(next)) return;
        var entered = dir.opposite();
        switch (layout.kind(next)) {
            case CABLE -> {
                int length = bars + 1;
                if (length <= SEGMENT_LIMIT && length < best.getOrDefault(next, Integer.MAX_VALUE)) {
                    best.put(next, length);
                    queue.addLast(new Step<>(next, length, false));
                }
            }
            case RELAY -> {
                if (!takesIn(layout, next, entered)) return; // that side is its output
                reached.add(next);
                if (0 < best.getOrDefault(next, Integer.MAX_VALUE)) {
                    best.put(next, 0);
                    queue.addLast(new Step<>(next, 0, true));
                }
            }
            case BUFFER -> {
                if (takesIn(layout, next, entered)) reached.add(next);
            }
            case CONSUMER -> reached.add(next);
            default -> { }
        }
    }

    /** Every generator, store or relay whose output reaches {@code origin} through its input sides. */
    static <T> Set<T> upstream(Layout<T> layout, T origin) {
        var reached = new LinkedHashSet<T>();
        var best = new HashMap<T, Integer>();
        var queue = new ArrayDeque<Step<T>>();
        var kind = layout.kind(origin);
        boolean buffered = kind == Kind.BUFFER || kind == Kind.RELAY;
        // External plugins request power at their own machine blocks, which have no local role.
        if (buffered || kind == Kind.CONSUMER || kind == Kind.NONE) {
            for (var dir : Dir.values()) {
                if (buffered && dir == layout.front(origin)) continue;
                enterUp(layout, origin, dir, 0, reached, best, queue);
            }
        }
        while (!queue.isEmpty()) {
            var step = queue.removeFirst();
            if (best.getOrDefault(step.node(), Integer.MAX_VALUE) < step.bars()) continue;
            for (var dir : Dir.values()) {
                if (step.relay() && dir == layout.front(step.node())) continue; // walk back through its input sides
                enterUp(layout, step.node(), dir, step.bars(), reached, best, queue);
            }
        }
        reached.remove(origin);
        return reached;
    }

    private static <T> void enterUp(Layout<T> layout, T from, Dir dir, int bars, Set<T> reached,
                                    Map<T, Integer> best, ArrayDeque<Step<T>> queue) {
        var next = layout.step(from, dir);
        if (next == null || !layout.loaded(next)) return;
        var entered = dir.opposite();
        switch (layout.kind(next)) {
            case CABLE -> {
                int length = bars + 1;
                if (length <= SEGMENT_LIMIT && length < best.getOrDefault(next, Integer.MAX_VALUE)) {
                    best.put(next, length);
                    queue.addLast(new Step<>(next, length, false));
                }
            }
            case SOURCE -> reached.add(next);
            case RELAY -> {
                if (!givesOut(layout, next, entered)) return; // only its output side feeds us
                reached.add(next);
                if (0 < best.getOrDefault(next, Integer.MAX_VALUE)) {
                    best.put(next, 0);
                    queue.addLast(new Step<>(next, 0, true));
                }
            }
            case BUFFER -> {
                if (givesOut(layout, next, entered)) reached.add(next);
            }
            default -> { }
        }
    }
}
