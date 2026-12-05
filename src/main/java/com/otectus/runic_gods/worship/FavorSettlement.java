package com.otectus.runic_gods.worship;

import com.otectus.runic_gods.capability.BlessingState;
import com.otectus.runic_gods.capability.PlayerDivinityData;
import com.otectus.runic_gods.config.MaintenanceClock;
import com.otectus.runic_gods.data.GodDefinition;
import com.otectus.runic_gods.favor.FavorCalculator;
import com.otectus.runic_gods.state.BlessingStateMachine;
import org.jetbrains.annotations.Nullable;

/**
 * Charges elapsed time against a player's favor exactly once.
 *
 * Decay is measured from a single settlement marker that only this class
 * advances - one per clock. The 0.2.0 behaviour of pushing a "last update"
 * timestamp forward on every prayer, offering or command is what let a player
 * erase accrued decay simply by acting, so no action touches the markers.
 *
 * On the online clock, decay accrues per 24 hours of play and nothing accrues
 * while the player is away. On the real-time clock, offline time decays too,
 * capped per settlement by the policy, unless the policy disables offline decay,
 * in which case only played time is charged.
 *
 * Kept separate from {@link WorshipService} so the arithmetic can be driven by
 * a fake clock in tests without a live server behind it.
 */
final class FavorSettlement {

    private FavorSettlement() {
    }

    /**
     * @param pauseWhilePraying honour an active prayer session as a decay pause
     * @param offlineCapMs      most elapsed wall-clock time a single settlement may charge
     * @param clock             the clock decay is measured on
     * @param offlineDecay      whether real time spent offline decays favor
     */
    record Policy(boolean pauseWhilePraying, long offlineCapMs, MaintenanceClock clock, boolean offlineDecay) {
        /** The 0.2 real-time policy, kept for callers that predate the profiles. */
        Policy(boolean pauseWhilePraying, long offlineCapMs) {
            this(pauseWhilePraying, offlineCapMs, MaintenanceClock.REAL_TIME, true);
        }

        static Policy of(FaithPolicy policy) {
            return new Policy(policy.pauseWhilePraying(), policy.offlineCapMs(), policy.clock(), policy.offlineDecay());
        }
    }

    record Outcome(float oldFavor, float newFavor,
                   BlessingState oldState, BlessingState newState,
                   long chargedMs) {
        boolean changed() {
            return oldFavor != newFavor || oldState != newState;
        }
    }

    static Outcome settle(PlayerDivinityData data, @Nullable GodDefinition god, long nowMs,
                          boolean prayerActive, Policy policy) {
        float oldFavor = data.getFavor();
        BlessingState oldState = data.getBlessingState();
        boolean paused = prayerActive && policy.pauseWhilePraying();
        if (god != null && oldFavor > FavorCalculator.maxFavor(god)) {
            // Only a save from before the cap can hold this; its migration record keeps the original.
            com.otectus.runic_gods.RunicGodsMod.LOGGER.info(
                    "Favor {} exceeds {}'s cap of {}; clamping it. The pre-0.3 value stays in the player's MigrationRecord.",
                    oldFavor, god.id(), FavorCalculator.maxFavor(god));
            data.setFavor(FavorCalculator.clamp(oldFavor, god));
        }

        long chargedMs;
        if (policy.clock() == MaintenanceClock.REAL_TIME && policy.offlineDecay()) {
            long marker = data.getLastSettledEpochMs();
            if (marker <= 0L) {
                marker = nowMs;
            }
            // A host clock corrected backwards must refund nothing and charge nothing.
            long elapsed = Math.max(0L, nowMs - marker);
            chargedMs = Math.min(elapsed, Math.max(0L, policy.offlineCapMs()));
        } else {
            long online = data.getClock().onlineTicks();
            long elapsedTicks = Math.max(0L, online - data.getClock().settledOnline());
            chargedMs = elapsedTicks * 50L;
        }

        if (!paused && chargedMs > 0L && decays(oldState)) {
            data.setFavor(FavorCalculator.decayedFavor(data.getFavor(), god, chargedMs));
        }

        // Advance both markers across the pause and across anything the cap
        // forgave, so time is never charged again on the next settlement.
        data.advanceSettlement(nowMs);
        data.getClock().setSettledOnline(data.getClock().onlineTicks());

        BlessingState derived = BlessingStateMachine.deriveState(data, god, nowMs);
        if (derived != oldState && BlessingTransitions.isLegal(oldState, derived)) {
            data.setBlessingState(derived);
        }

        return new Outcome(oldFavor, data.getFavor(), oldState, data.getBlessingState(),
                paused ? 0L : chargedMs);
    }

    /** Only a bound player carries favor worth decaying. */
    private static boolean decays(BlessingState state) {
        return state == BlessingState.ACTIVE
                || state == BlessingState.HALTED
                || state == BlessingState.MISSING_DEITY;
    }
}
