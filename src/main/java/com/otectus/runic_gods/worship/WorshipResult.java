package com.otectus.runic_gods.worship;

import com.otectus.runic_gods.capability.BlessingState;
import com.otectus.runic_gods.capability.DivineTier;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Optional;

/**
 * Everything one transaction did, as a value. Commands, messages, telemetry and
 * tests read this instead of re-deriving the rules for themselves.
 *
 * Grace and trial membership are accessors, not persisted states - see
 * {@link BlessingTransitions} for why the enum is not extended.
 */
public record WorshipResult(
        @Nullable String oldGodId,
        @Nullable String newGodId,
        float oldFavor,
        float newFavor,
        DivineTier oldTier,
        DivineTier newTier,
        BlessingState oldState,
        BlessingState newState,
        boolean effectsChanged,
        List<String> eventsEmitted,
        long graceRemainingMs,
        boolean inTrial,
        Optional<WorshipRejection> rejection
) {
    public WorshipResult {
        eventsEmitted = List.copyOf(eventsEmitted);
    }

    public boolean accepted() {
        return rejection.isEmpty();
    }

    public boolean tierChanged() {
        return oldTier != newTier;
    }

    public boolean stateChanged() {
        return oldState != newState;
    }

    /**
     * Inside the offering grace window: bound, blessings still applying, and the
     * window has not lapsed. Derived on every commit, never stored.
     */
    public boolean isInGrace() {
        return newState == BlessingState.ACTIVE && graceRemainingMs > 0L;
    }

    /** Mid apostasy trial - the {@code inApostasyTrial} flag, surfaced. */
    public boolean isInTrial() {
        return inTrial;
    }

    /** A refusal that mutated nothing; the before-values are also the after-values. */
    public static WorshipResult rejected(WorshipRejection rejection,
                                         @Nullable String godId,
                                         float favor,
                                         DivineTier tier,
                                         BlessingState state,
                                         boolean inTrial) {
        return new WorshipResult(godId, godId, favor, favor, tier, tier, state, state,
                false, List.of(), 0L, inTrial, Optional.of(rejection));
    }

    /** A refusal taken before any capability could even be read. */
    public static WorshipResult rejected(WorshipRejection rejection) {
        return rejected(rejection, null, 0.0f, DivineTier.NONE, BlessingState.UNBOUND, false);
    }
}
