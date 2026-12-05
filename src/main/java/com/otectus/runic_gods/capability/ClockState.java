package com.otectus.runic_gods.capability;

import com.otectus.runic_gods.config.MaintenanceClock;
import com.otectus.runic_gods.util.SafeEnums;
import net.minecraft.nbt.CompoundTag;

/**
 * A player's own play-time clock and the deadlines measured on it.
 *
 * {@code onlineTicks} only advances while the player is in the world: the
 * server samples it at each settlement and adds the ticks since the previous
 * sample, never more than a bounded step, so a stalled server, a long pause or
 * a wall-clock jump cannot fast-forward anything. Deadlines on this clock are
 * absolute values of {@code onlineTicks}.
 *
 * {@code mode} records which clock the player's live deadlines use. A profile
 * switch converts them once, on the next settlement, and records the new mode,
 * so a saved timestamp is never reinterpreted under a different clock. A new
 * record starts on the real-time clock, matching every 0.2 save, and the first
 * settlement under an online-clock profile converts it.
 */
public final class ClockState {

    /** The largest single step a sample may add: anything longer is a stall, not play. */
    public static final long MAX_SAMPLE_STEP = 2_400L;

    private long onlineTicks;
    private MaintenanceClock mode = MaintenanceClock.REAL_TIME;
    /** ONLINE clock: the {@link #onlineTicks} value the offering grace window ends at. */
    private long graceEnd;
    /** {@link #onlineTicks} of the last completed prayer; negative when never. */
    private long lastPrayer = -1L;
    /** ONLINE clock: the {@link #onlineTicks} value a faith-change cooldown ends at. */
    private long faithCooldownEnd;
    /** ONLINE clock: the {@link #onlineTicks} value a latent curse ends at. */
    private long curseEnd;
    /** {@link #onlineTicks} up to which online decay has been charged. */
    private long settledOnline;
    /** Server tick of the last sample; negative while the player is not being sampled. */
    private transient long lastSample = -1L;

    public long onlineTicks() {
        return onlineTicks;
    }

    public MaintenanceClock mode() {
        return mode;
    }

    public void setMode(MaintenanceClock mode) {
        this.mode = mode == null ? MaintenanceClock.ONLINE : mode;
    }

    public long graceEnd() {
        return graceEnd;
    }

    public void setGraceEnd(long end) {
        this.graceEnd = Math.max(0L, end);
    }

    /** Renews the grace window: it now ends {@code graceTicks} of play from here. */
    public void renewGrace(long graceTicks) {
        this.graceEnd = onlineTicks + Math.max(0L, graceTicks);
    }

    /** Online ticks left in the grace window; zero once it has lapsed. */
    public long graceRemaining() {
        return Math.max(0L, graceEnd - onlineTicks);
    }

    public long lastPrayer() {
        return lastPrayer;
    }

    public void markPrayer() {
        this.lastPrayer = onlineTicks;
    }

    public long faithCooldownEnd() {
        return faithCooldownEnd;
    }

    public void setFaithCooldownEnd(long end) {
        this.faithCooldownEnd = Math.max(0L, end);
    }

    public long curseEnd() {
        return curseEnd;
    }

    public void setCurseEnd(long end) {
        this.curseEnd = Math.max(0L, end);
    }

    public long settledOnline() {
        return settledOnline;
    }

    public void setSettledOnline(long settled) {
        this.settledOnline = Math.max(0L, settled);
    }

    /** Starts sampling at {@code serverTick} without counting anything before it. */
    public void beginSampling(long serverTick) {
        this.lastSample = serverTick;
    }

    public void stopSampling() {
        this.lastSample = -1L;
    }

    public boolean sampling() {
        return lastSample >= 0L;
    }

    /**
     * Adds the online time since the last sample, bounded by {@link #MAX_SAMPLE_STEP}.
     *
     * @param pauseMaintenance an active prayer: the grace window does not shrink
     * @return the ticks added
     */
    public long sample(long serverTick, boolean pauseMaintenance) {
        if (lastSample < 0L) {
            lastSample = serverTick;
            return 0L;
        }
        long step = Math.max(0L, Math.min(MAX_SAMPLE_STEP, serverTick - lastSample));
        lastSample = serverTick;
        onlineTicks += step;
        if (pauseMaintenance && graceEnd > onlineTicks - step) {
            // Praying is devotion: the window does not shrink while it lasts.
            graceEnd += step;
        }
        return step;
    }

    /** Test seam: advance the online clock directly. */
    public void advanceForTests(long ticks) {
        onlineTicks += Math.max(0L, ticks);
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putLong("Online", onlineTicks);
        tag.putString("Mode", mode.name());
        tag.putLong("GraceEnd", graceEnd);
        tag.putLong("LastPrayer", lastPrayer);
        tag.putLong("FaithCooldownEnd", faithCooldownEnd);
        tag.putLong("CurseEnd", curseEnd);
        tag.putLong("SettledOnline", settledOnline);
        return tag;
    }

    public void load(CompoundTag tag) {
        onlineTicks = Math.max(0L, tag.getLong("Online"));
        mode = SafeEnums.parse(MaintenanceClock.class, tag.getString("Mode"), MaintenanceClock.REAL_TIME);
        graceEnd = Math.max(0L, tag.getLong("GraceEnd"));
        lastPrayer = tag.contains("LastPrayer") ? tag.getLong("LastPrayer") : -1L;
        faithCooldownEnd = Math.max(0L, tag.getLong("FaithCooldownEnd"));
        curseEnd = Math.max(0L, tag.getLong("CurseEnd"));
        settledOnline = Math.max(0L, Math.min(onlineTicks, tag.getLong("SettledOnline")));
    }

    public void copyFrom(ClockState other) {
        this.onlineTicks = other.onlineTicks;
        this.mode = other.mode;
        this.graceEnd = other.graceEnd;
        this.lastPrayer = other.lastPrayer;
        this.faithCooldownEnd = other.faithCooldownEnd;
        this.curseEnd = other.curseEnd;
        this.settledOnline = other.settledOnline;
        this.lastSample = other.lastSample;
    }

    /**
     * What an unbind forgets, mirroring the real-time fields it clears: the grace
     * and prayer marks and any pending cooldown or curse. The clock itself and
     * its mode are never reset.
     */
    public void resetWorship() {
        this.graceEnd = onlineTicks;
        this.lastPrayer = -1L;
        this.settledOnline = onlineTicks;
        this.faithCooldownEnd = 0L;
        this.curseEnd = 0L;
    }
}
