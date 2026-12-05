package com.otectus.runic_gods.time;

/**
 * The two time bases this mod is allowed to measure with.
 *
 * Wall-clock epoch milliseconds keep running while the server is down, so they
 * own the durations that are meant to accrue offline: favor decay, offering
 * grace, latent curses and the apostasy cooldown. Server ticks stop with the
 * server, so they own the durations that must not accrue offline: prayer
 * sessions, trial phases and monument or weapon cooldowns.
 *
 * Passing a clock rather than calling {@code System.currentTimeMillis} directly
 * is what makes settlement testable without a running server.
 */
public interface GameClock {

    /** Overworld game time, in ticks. Frozen while no server is running. */
    long currentTick();

    /** Wall-clock time, in milliseconds since the epoch. */
    long currentEpochMs();
}
