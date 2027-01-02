package com.dunerealms.menus;

/** Rihla transfer tax, for previews only. The backend is authoritative. Rules from the Rihla Money Transfer page. */
final class Rihla {
    private Rihla() {}
    static final long THRESHOLD_MINOR = 300_000;           // 3,000.00 DM

    /** 1% of the full amount up to and including 3,000 DM, 5% above; rounded UP to the next cent. */
    static long tax(long amountMinor) {
        long pct = amountMinor <= THRESHOLD_MINOR ? 1 : 5;
        return (amountMinor * pct + 99) / 100;
    }
    static long total(long amountMinor) { return amountMinor + tax(amountMinor); }
    static String rateText() { return "1% up to 3,000 DM · 5% above"; }
}
