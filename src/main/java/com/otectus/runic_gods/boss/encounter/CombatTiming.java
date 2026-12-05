package com.otectus.runic_gods.boss.encounter;

/** Shared server timing limits. Enrage may shorten pacing, never erase counterplay. */
public final class CombatTiming {
    public static final int MIN_TELEGRAPH = 10;
    public static final int MIN_RECOVERY = 10;
    public static final int TARGET_RECHECK = 10;
    public static final int TARGET_HOLD = 60;
    public static final int MIN_REPATH = 10;
    public static final int FAILED_REPATH = 30;

    private CombatTiming() { }

    public static int telegraph(int ticks) {
        return Math.max(MIN_TELEGRAPH, Math.min(1200, ticks));
    }

    public static int recovery(int ticks) {
        return Math.max(MIN_RECOVERY, Math.min(1200, ticks));
    }

    public static boolean shouldRepath(int remaining, boolean done, boolean moved, boolean stuck) {
        return remaining <= 0 && (done || moved || stuck);
    }

    public static boolean shouldSwitchTarget(double currentScore, double candidateScore, int heldTicks) {
        return heldTicks >= TARGET_HOLD && candidateScore > currentScore * 1.35 + 2.0;
    }
}
