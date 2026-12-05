package com.otectus.runic_gods.state;

import com.otectus.runic_gods.capability.BlessingState;
import com.otectus.runic_gods.capability.DivineTier;
import com.otectus.runic_gods.capability.PlayerDivinityData;
import com.otectus.runic_gods.data.GodDefinition;
import com.otectus.runic_gods.favor.FavorCalculator;
import org.jetbrains.annotations.Nullable;

/**
 * Derives what a player's blessing state and tier ought to be. It writes
 * nothing: {@code worship.WorshipService} is the only path allowed to commit a
 * derivation to the capability, so these are calculators it invokes rather than
 * a competing mutation path.
 */
public final class BlessingStateMachine {

    private BlessingStateMachine() {
    }

    /**
     * The state a player should be in given the current definition and time.
     *
     * A removed definition parks the player in MISSING_DEITY; a definition that
     * comes back on a later reload settles them straight out of it again.
     */
    public static BlessingState deriveState(PlayerDivinityData data, @Nullable GodDefinition god, long nowMs) {
        BlessingState current = data.getBlessingState();
        if (current == BlessingState.UNBOUND || current == BlessingState.UNBOUND_COOLDOWN) {
            return current;
        }
        if (data.getChosenGodId() == null) {
            return BlessingState.UNBOUND;
        }
        if (god == null) {
            return BlessingState.MISSING_DEITY;
        }

        boolean lapsed = FavorCalculator.graceRemainingMs(data, god, nowMs) <= 0L;
        if (current == BlessingState.MISSING_DEITY) {
            return lapsed ? BlessingState.HALTED : BlessingState.ACTIVE;
        }
        if (current == BlessingState.ACTIVE && lapsed) {
            return BlessingState.HALTED;
        }
        return current;
    }

    /** What a completed prayer would produce. Pure - the caller commits it. */
    public static Outcome onPrayerCompleted(PlayerDivinityData data, @Nullable GodDefinition god, float favorGain) {
        float favor = FavorCalculator.clamp(data.getFavor() + favorGain, god);
        return new Outcome(favor, FavorCalculator.computeTier(god, favor), data.getBlessingState());
    }

    /**
     * What an accepted offering would produce. An offering also lifts a halted
     * player back to ACTIVE, since it restarts the grace window.
     */
    public static Outcome onOfferingAccepted(PlayerDivinityData data, @Nullable GodDefinition god, float favorGain) {
        float favor = FavorCalculator.clamp(data.getFavor() + favorGain, god);
        BlessingState state = data.getBlessingState();
        if (god != null && state == BlessingState.HALTED) {
            state = BlessingState.ACTIVE;
        }
        return new Outcome(favor, FavorCalculator.computeTier(god, favor), state);
    }

    public static boolean isEffectsActive(PlayerDivinityData data) {
        return data.getBlessingState() == BlessingState.ACTIVE;
    }

    public static boolean canReceiveBlessings(PlayerDivinityData data) {
        return data.getBlessingState() == BlessingState.ACTIVE;
    }

    public static boolean isSubjectToRivalPressure(PlayerDivinityData data) {
        return data.getBlessingState() == BlessingState.ACTIVE ||
               data.getBlessingState() == BlessingState.HALTED;
    }

    /** A derivation the caller has not committed yet. */
    public record Outcome(float favor, DivineTier tier, BlessingState state) {
    }
}
