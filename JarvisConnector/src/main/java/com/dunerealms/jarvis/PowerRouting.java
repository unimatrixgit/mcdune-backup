package com.dunerealms.jarvis;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Pure rules for how power moves, written like Tekkit Classic's BatBox and MFE: cables conduct in both directions,
 * and every block that stores or relays power takes it in on every side except its front and gives it out only
 * through its front. Generators give out on every side and machines take in on every side. The world is reached
 * through {@link Layout}, so the rules can be tested without a server.
 */
final class PowerRouting {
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
        CABLE,      // conducts both ways, no distance limit
        SOURCE,     // generator: gives out on every side
        BUFFER,     // BatBox or power storage: takes in on every side but the front, gives out at the front
        RELAY,      // a storage device that also starts a new cable segment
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

    private record Step<T>(T node, boolean relay) {}

    private PowerRouting() {}

    /** Every machine, store or relay that the power leaving {@code origin} can reach. */
    static <T> Set<T> downstream(Layout<T> layout, T origin) {
        var reached = new LinkedHashSet<T>();
        var visited = new HashSet<T>();
        visited.add(origin);
        var queue = new ArrayDeque<Step<T>>();
        switch (layout.kind(origin)) {
            case SOURCE -> {
                for (var dir : Dir.values()) enterDown(layout, origin, dir, reached, visited, queue);
            }
            case BUFFER, RELAY -> {
                var front = layout.front(origin);
                if (front != null) enterDown(layout, origin, front, reached, visited, queue);
                else for (var dir : Dir.values()) enterDown(layout, origin, dir, reached, visited, queue);
            }
            default -> { }
        }
        while (!queue.isEmpty()) {
            var step = queue.removeFirst();
            if (step.relay() && layout.front(step.node()) != null) {
                enterDown(layout, step.node(), layout.front(step.node()), reached, visited, queue);
            } else {
                for (var dir : Dir.values()) enterDown(layout, step.node(), dir, reached, visited, queue);
            }
        }
        reached.remove(origin);
        return reached;
    }

    private static <T> void enterDown(Layout<T> layout, T from, Dir dir, Set<T> reached,
                                      Set<T> visited, ArrayDeque<Step<T>> queue) {
        var next = layout.step(from, dir);
        if (next == null || !layout.loaded(next)) return;
        var entered = dir.opposite();
        switch (layout.kind(next)) {
            case CABLE -> {
                if (visited.add(next)) queue.addLast(new Step<>(next, false));
            }
            case RELAY -> {
                if (!takesIn(layout, next, entered)) return; // that side is its output
                reached.add(next);
                if (visited.add(next)) queue.addLast(new Step<>(next, true));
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
        var visited = new HashSet<T>();
        visited.add(origin);
        var queue = new ArrayDeque<Step<T>>();
        var kind = layout.kind(origin);
        boolean buffered = kind == Kind.BUFFER || kind == Kind.RELAY;
        // External plugins request power at their own machine blocks, which have no local role.
        if (buffered || kind == Kind.CONSUMER || kind == Kind.NONE) {
            for (var dir : Dir.values()) {
                if (buffered && dir == layout.front(origin)) continue;
                enterUp(layout, origin, dir, reached, visited, queue);
            }
        }
        while (!queue.isEmpty()) {
            var step = queue.removeFirst();
            for (var dir : Dir.values()) {
                if (step.relay() && dir == layout.front(step.node())) continue; // walk back through its input sides
                enterUp(layout, step.node(), dir, reached, visited, queue);
            }
        }
        reached.remove(origin);
        return reached;
    }

    private static <T> void enterUp(Layout<T> layout, T from, Dir dir, Set<T> reached,
                                    Set<T> visited, ArrayDeque<Step<T>> queue) {
        var next = layout.step(from, dir);
        if (next == null || !layout.loaded(next)) return;
        var entered = dir.opposite();
        switch (layout.kind(next)) {
            case CABLE -> {
                if (visited.add(next)) queue.addLast(new Step<>(next, false));
            }
            case SOURCE -> reached.add(next);
            case RELAY -> {
                if (!givesOut(layout, next, entered)) return; // only its output side feeds us
                reached.add(next);
                if (visited.add(next)) queue.addLast(new Step<>(next, true));
            }
            case BUFFER -> {
                if (givesOut(layout, next, entered)) reached.add(next);
            }
            default -> { }
        }
    }
}
