package com.dunerealms.notices;

import java.util.*;

final class Sessions<T> {
    private final Set<T> visible = Collections.newSetFromMap(new IdentityHashMap<>());
    synchronized boolean join(T session, boolean first, boolean silent) {
        return first && !silent && visible.add(session);
    }
    synchronized boolean leave(T session) {
        return visible.remove(session);
    }
}
