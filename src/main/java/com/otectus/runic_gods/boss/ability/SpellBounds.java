package com.otectus.runic_gods.boss.ability;

/** Runtime safety also applies to non-strict datapacks and programmatically supplied definitions. */
public final class SpellBounds {
    public static final int MAX_POOL_ENTRIES = 64;
    public static final int MAX_WEIGHT = 1_000_000;
    private SpellBounds() {}

    public static int eligibleWeight(int weight, double range, double distanceSquared) {
        if (!Double.isFinite(range) || range < 0 || !Double.isFinite(distanceSquared) || distanceSquared < 0) return 0;
        double boundedRange = Math.min(2048, range);
        return boundedRange * boundedRange >= distanceSquared ? Math.max(0, Math.min(MAX_WEIGHT, weight)) : 0;
    }

    public static int level(int authored) {
        return Math.max(1, Math.min(1000, authored));
    }
}
