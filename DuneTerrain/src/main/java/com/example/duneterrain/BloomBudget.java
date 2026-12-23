package com.example.duneterrain;

import java.util.Arrays;

/** World ledger rows: x, z, creation time, expiry (zero while armed). */
final class BloomBudget {
    static final long DAY = 86_400_000L;

    static long[] reserve(long[] saved, int x, int z, long now, boolean armed) {
        if (saved.length % 4 != 0) return null;
        int recent = 0, used = 0;
        long[] next = new long[saved.length + 4];
        for (int i = 0; i < saved.length; i += 4) {
            if (saved[i+3] != 0 && saved[i+3] <= now) continue;
            if (saved[i+2] > now - DAY && ++recent >= 4) return null;
            long dx = saved[i] - x, dz = saved[i+1] - z;
            if (dx * dx + dz * dz < 5000L * 5000L) return null;
            System.arraycopy(saved, i, next, used, 4);
            used += 4;
        }
        next[used++] = x;
        next[used++] = z;
        next[used++] = now;
        next[used++] = armed ? 0 : now + DAY;
        return Arrays.copyOf(next, used);
    }

    // Previously generated markers still enforce spacing without consuming a new spawn.
    static long[] observe(long[] saved, int x, int z) {
        if (saved.length % 4 != 0) return saved;
        for (int i=0;i<saved.length;i+=4)
            if (saved[i]==x && saved[i+1]==z) return saved;
        long[] next=Arrays.copyOf(saved,saved.length+4);
        next[saved.length]=x;
        next[saved.length+1]=z;
        return next;
    }

    static boolean finish(long[] saved, int x, int z, long now) {
        for (int i = 0; i + 3 < saved.length; i += 4) {
            if (saved[i] == x && saved[i+1] == z && saved[i+3] == 0) {
                saved[i+3] = now + DAY;
                return true;
            }
        }
        return false;
    }
}
