package com.otectus.runic_gods.boss.encounter;

/**
 * The bounded multiplayer curve: {@code H_n = H_1 * (1 + 0.55 * (n-1)^0.75)} for
 * health and a shallower {@code 0.15 * (n-1)^0.75} for damage, so a full party
 * lengthens the fight far more than it sharpens it.
 */
public final class EncounterScaling {

    public static final double DEFAULT_HEALTH_COEFFICIENT = 0.55;
    public static final double DEFAULT_EXPONENT = 0.75;
    public static final double DEFAULT_DAMAGE_COEFFICIENT = 0.15;

    private EncounterScaling() {
    }

    public static double healthMultiplier(int playerCount) {
        return healthMultiplier(playerCount, DEFAULT_HEALTH_COEFFICIENT, DEFAULT_EXPONENT);
    }

    public static double healthMultiplier(int playerCount, double coefficient, double exponent) {
        return multiplier(playerCount, coefficient, exponent);
    }

    public static double damageMultiplier(int playerCount) {
        return damageMultiplier(playerCount, DEFAULT_DAMAGE_COEFFICIENT, DEFAULT_EXPONENT);
    }

    public static double damageMultiplier(int playerCount, double coefficient, double exponent) {
        return multiplier(playerCount, coefficient, exponent);
    }

    private static double multiplier(int playerCount, double coefficient, double exponent) {
        if (playerCount <= 1) return 1.0;
        return 1.0 + coefficient * Math.pow(playerCount - 1, exponent);
    }
}
