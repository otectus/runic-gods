package com.otectus.runic_gods.prayer;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

import java.util.UUID;

/**
 * One in-progress prayer.
 *
 * Timing is in server ticks rather than wall-clock milliseconds: a prayer is an
 * activity the player performs, so it must not advance while the server is
 * stopped or while the player is out of the world.
 *
 * The session also carries the identity of what is being prayed at - dimension,
 * monument position and the monument's own id - because position alone repeats
 * across dimensions and across a rebuilt monument.
 */
public class PrayerSession {
    private final UUID playerId;
    private final ResourceKey<Level> dimension;
    private final BlockPos monumentPos;
    private final UUID monumentToken;
    private final String godId;
    private final long startTick;
    private final long expectedCompletionTick;
    private final UUID nonce;
    private boolean interrupted;

    public PrayerSession(UUID playerId, ResourceKey<Level> dimension, BlockPos monumentPos,
                         UUID monumentToken, String godId, long startTick, int requiredSeconds) {
        this.playerId = playerId;
        this.dimension = dimension;
        this.monumentPos = monumentPos;
        this.monumentToken = monumentToken;
        this.godId = godId;
        this.startTick = startTick;
        this.expectedCompletionTick = startTick + (long) requiredSeconds * 20L;
        this.nonce = UUID.randomUUID();
        this.interrupted = false;
    }

    public UUID getPlayerId() {
        return playerId;
    }

    public ResourceKey<Level> getDimension() {
        return dimension;
    }

    public BlockPos getMonumentPos() {
        return monumentPos;
    }

    /** The monument's own id - identifies the instance, not the location. */
    public UUID getMonumentToken() {
        return monumentToken;
    }

    public String getGodId() {
        return godId;
    }

    public long getStartTick() {
        return startTick;
    }

    public long getExpectedCompletionTick() {
        return expectedCompletionTick;
    }

    /** Consumed exactly once by completion, so a repeated commit grants nothing. */
    public UUID getNonce() {
        return nonce;
    }

    public int getRequiredSeconds() {
        return (int) ((expectedCompletionTick - startTick) / 20L);
    }

    public boolean isInterrupted() {
        return interrupted;
    }

    public void setInterrupted(boolean interrupted) {
        this.interrupted = interrupted;
    }

    public long getElapsedTicks(long currentTick) {
        return Math.max(0L, currentTick - startTick);
    }

    public float getProgress(long currentTick) {
        long required = expectedCompletionTick - startTick;
        if (required <= 0L) {
            return 1.0f;
        }
        return Math.min(1.0f, (float) getElapsedTicks(currentTick) / required);
    }

    public boolean isComplete(long currentTick) {
        if (interrupted) {
            return false;
        }
        return currentTick >= expectedCompletionTick;
    }

    public int getRemainingSeconds(long currentTick) {
        long remainingTicks = expectedCompletionTick - currentTick;
        if (remainingTicks <= 0L) {
            return 0;
        }
        return (int) ((remainingTicks + 19L) / 20L);
    }
}
