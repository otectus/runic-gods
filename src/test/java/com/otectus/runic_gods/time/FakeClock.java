package com.otectus.runic_gods.time;

/**
 * An advanceable clock for settlement tests. Both bases move independently so a
 * test can model "the server was down for a day" (epoch moves, ticks do not).
 */
public final class FakeClock implements GameClock {
    private long tick;
    private long epochMs;

    public FakeClock(long tick, long epochMs) {
        this.tick = tick;
        this.epochMs = epochMs;
    }

    @Override
    public long currentTick() {
        return tick;
    }

    @Override
    public long currentEpochMs() {
        return epochMs;
    }

    /** Moves both bases forward as an online server would. */
    public FakeClock advanceTicks(long ticks) {
        this.tick += ticks;
        this.epochMs += ticks * 50L;
        return this;
    }

    /** Moves only wall-clock time, as a server outage would. */
    public FakeClock advanceEpochMs(long ms) {
        this.epochMs += ms;
        return this;
    }

    /** Moves wall-clock time backwards, as an operator correcting the host clock would. */
    public FakeClock rewindEpochMs(long ms) {
        this.epochMs -= ms;
        return this;
    }
}
