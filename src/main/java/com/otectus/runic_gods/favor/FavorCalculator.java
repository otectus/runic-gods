package com.otectus.runic_gods.favor;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.capability.DivineTier;
import com.otectus.runic_gods.capability.PlayerDivinityData;
import com.otectus.runic_gods.data.GodDefinition;
import com.otectus.runic_gods.data.RunicGodsDataManager;
import com.otectus.runic_gods.util.RunicIds;
import org.jetbrains.annotations.Nullable;

/**
 * Favor arithmetic and nothing else.
 *
 * Every method here is a pure calculation over values the caller supplies.
 * The one path allowed to write the result of these calculations back to a
 * player is {@code worship.WorshipService}; a second mutating path is exactly
 * how the decay-reset exploit arose.
 */
public final class FavorCalculator {
    private static final double MS_PER_DAY = 86_400_000.0;

    private FavorCalculator() {
    }

    /** Favor after {@code elapsedMs} of decay at the god's authored rate. */
    public static float decayedFavor(float favor, GodDefinition god, long elapsedMs) {
        if (god == null || elapsedMs <= 0L) {
            return favor;
        }
        double decayed = god.favor().decayPerDay() * (elapsedMs / MS_PER_DAY);
        return clamp((float) (favor - decayed), god);
    }

    /**
     * The favor a player would hold right now if settlement ran this instant.
     * A read-only projection - it does not advance the settlement marker.
     */
    public static float projectFavor(PlayerDivinityData data, @Nullable GodDefinition god, long nowMs) {
        if (god == null || data.getChosenGodId() == null) {
            return data.getFavor();
        }
        return decayedFavor(data.getFavor(), god, Math.max(0L, nowMs - data.getLastSettledEpochMs()));
    }

    /**
     * Favor clamped into the definition's own range, {@code 0..favor.cap}. The
     * cap (100 by default, never below the ascendant threshold) leaves a little
     * headroom above the top tier without banking favor indefinitely against
     * future decay.
     */
    public static float clamp(float favor, @Nullable GodDefinition god) {
        if (!Float.isFinite(favor)) {
            return 0.0f;
        }
        float bounded = Math.max(0.0f, favor);
        float max = maxFavor(god);
        return Math.min(bounded, max);
    }

    public static float maxFavor(@Nullable GodDefinition god) {
        if (god == null) {
            return Float.MAX_VALUE;
        }
        double cap = god.favor().cap();
        // A definition with no positive cap declares no ceiling.
        return cap > 0 && Double.isFinite(cap) ? (float) cap : Float.MAX_VALUE;
    }

    public static DivineTier computeTier(@Nullable GodDefinition god, float favor) {
        return god == null ? DivineTier.NONE : DivineTier.computeFromFavor(favor, god);
    }

    /** Hours left in the offering grace window, floored at zero. */
    public static long getHoursUntilHalted(PlayerDivinityData data, @Nullable GodDefinition god, long nowMs) {
        return Math.max(0L, graceRemainingMs(data, god, nowMs)) / 3_600_000L;
    }

    /**
     * Milliseconds left in the offering grace window on the player's own clock;
     * zero once it has lapsed.
     */
    public static long graceRemainingMs(PlayerDivinityData data, @Nullable GodDefinition god, long nowMs) {
        return com.otectus.runic_gods.worship.FaithClock.graceRemainingMs(data, god, nowMs);
    }

    /** The definition a player is bound to, or null if unbound or removed. */
    @Nullable
    public static GodDefinition getGod(PlayerDivinityData data) {
        if (data.getChosenGodId() == null) {
            return null;
        }
        return RunicIds.tryResolve(data.getChosenGodId(), RunicGodsMod.MODID)
                .map(id -> RunicGodsDataManager.getGods().get(id))
                .orElse(null);
    }
}
