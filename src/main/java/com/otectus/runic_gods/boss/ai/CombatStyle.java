package com.otectus.runic_gods.boss.ai;

/**
 * Maps weapon types to combo animation sequences with per-step timing data.
 * Each style defines a chain of GeckoLib animations that cycle during melee combat,
 * replicating Better Combat's directional swing + windup/strike/recovery feel.
 */
public enum CombatStyle {
    SWORD(
            new String[]{
                    "animation.god_boss.combo_slash_right",
                    "animation.god_boss.combo_slash_left",
                    "animation.god_boss.combo_overhead"
            },
            new int[]{12, 12, 15},          // tick lengths (0.6s, 0.6s, 0.75s)
            new float[]{0.42f, 0.42f, 0.47f} // strike fraction
    ),
    AXE(
            new String[]{
                    "animation.god_boss.combo_chop_right",
                    "animation.god_boss.combo_chop_left"
            },
            new int[]{16, 17},               // tick lengths (0.8s, 0.85s)
            new float[]{0.50f, 0.47f}
    ),
    UNARMED(
            new String[]{
                    "animation.god_boss.combo_punch_jab",
                    "animation.god_boss.combo_punch_cross",
                    "animation.god_boss.combo_punch_uppercut"
            },
            new int[]{8, 9, 11},             // tick lengths (0.4s, 0.45s, 0.55s)
            new float[]{0.38f, 0.38f, 0.45f}
    );

    private final String[] animationNames;
    private final int[] tickLengths;
    private final float[] strikeFractions;

    CombatStyle(String[] animationNames, int[] tickLengths, float[] strikeFractions) {
        this.animationNames = animationNames;
        this.tickLengths = tickLengths;
        this.strikeFractions = strikeFractions;
    }

    public String getAnimation(int comboStep) {
        return animationNames[comboStep % animationNames.length];
    }

    public int getStrikeTick(int comboStep) {
        int idx = comboStep % tickLengths.length;
        return Math.round(tickLengths[idx] * strikeFractions[idx]);
    }

    public int getTotalTicks(int comboStep) {
        return tickLengths[comboStep % tickLengths.length];
    }

    public int getComboLength() {
        return animationNames.length;
    }

    /**
     * Scales tick lengths by a multiplier (e.g., 0.8 = 20% faster).
     * Returns a new total-ticks value; does not mutate the enum.
     */
    public int getScaledTotalTicks(int comboStep, double speedMultiplier) {
        return Math.max(1, (int) Math.round(getTotalTicks(comboStep) * speedMultiplier));
    }

    public int getScaledStrikeTick(int comboStep, double speedMultiplier) {
        return Math.max(1, (int) Math.round(getStrikeTick(comboStep) * speedMultiplier));
    }

    /**
     * Classifies a weapon registry name into a combat style.
     */
    public static CombatStyle fromWeaponId(String weaponId) {
        if (weaponId == null || weaponId.isEmpty()) return UNARMED;
        String lower = weaponId.toLowerCase(java.util.Locale.ROOT);
        if (lower.contains("axe") || lower.contains("hammer") || lower.contains("mace")
                || lower.contains("halberd") || lower.contains("cleaver")) {
            return AXE;
        }
        if (lower.contains("sword") || lower.contains("katana") || lower.contains("rapier")
                || lower.contains("cutlass") || lower.contains("blade") || lower.contains("saber")
                || lower.contains("scimitar") || lower.contains("glaive")) {
            return SWORD;
        }
        if (lower.contains("fist") || lower.contains("gauntlet") || lower.contains("knuckle")) {
            return UNARMED;
        }
        // Default to sword for unrecognized weapons
        return SWORD;
    }
}
