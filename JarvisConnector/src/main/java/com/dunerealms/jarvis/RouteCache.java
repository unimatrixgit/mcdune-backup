package com.dunerealms.jarvis;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/** Remembers each block's routes for one power update, so every generator, BatBox and machine shares one walk. */
final class RouteCache<T> {
    private final PowerRouting.Layout<T> layout;
    private final Map<T, Set<T>> downstream = new HashMap<>();
    private final Map<T, Set<T>> upstream = new HashMap<>();

    RouteCache(PowerRouting.Layout<T> layout) { this.layout = layout; }

    Set<T> reaches(T origin) {
        var cached = downstream.get(origin);
        if (cached == null) {
            cached = PowerRouting.downstream(layout, origin);
            downstream.put(origin, cached);
        }
        return cached;
    }

    Set<T> feeders(T origin) {
        var cached = upstream.get(origin);
        if (cached == null) {
            cached = PowerRouting.upstream(layout, origin);
            upstream.put(origin, cached);
        }
        return cached;
    }
}
