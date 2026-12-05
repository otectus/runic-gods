package com.otectus.runic_gods.apostasy;

import org.jetbrains.annotations.Nullable;

import java.util.Locale;

/**
 * The third phase of a departure trial. A god's JSON names one under
 * {@code apostasy.trials.finale}; a god that names none, and every departure
 * under the Classic profile, ends with LEGACY - the data's pursuer, as in 0.2.
 */
public enum TrialFinale {
    /** Mend a broken construct: heal a ruined iron golem with iron ingots. */
    MEND,
    /** Run a timed route: reach three waypoints before the phase ends. */
    ROUTE,
    /** Survive an honorable duel: face a champion without leaving the ring. */
    DUEL,
    /** Satisfy an edict: strike nothing that has not struck you. */
    EDICT,
    /** Escort a soul: lead a lost soul to its rest. */
    ESCORT,
    /** Solve an arcane sequence: face and crouch toward the shown directions in order. */
    SEQUENCE,
    /** Accept a bounded gamble: a seeded coin, at worst a phase of weakness. */
    GAMBLE,
    /** Restore a damaged grove: plant saplings or flowers in fresh soil. */
    GROVE,
    /** The data-defined pursuer: the Warden for the built-in gods. */
    LEGACY;

    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** Won by enduring the phase; the others are won by finishing an objective. */
    public boolean survival() {
        return this == DUEL || this == EDICT || this == GAMBLE || this == LEGACY;
    }

    @Nullable
    public static TrialFinale parse(@Nullable String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
