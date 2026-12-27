package com.otectus.runic_gods.omen;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import org.jetbrains.annotations.Nullable;

/**
 * Server-wide divine manifestation / world omen pacing state persisted inside
 * {@code GodWorldState} so global omens honor cooldowns cleanly across restarts.
 */
public final class WorldOmenState {

    @Nullable
    private String activeOmenId;
    @Nullable
    private String activeGodId;
    @Nullable
    private String dimension;
    @Nullable
    private BlockPos origin;
    private long endTick;
    private long lastWorldOmenTick;

    public boolean hasActive(long nowTick) {
        return activeOmenId != null && !activeOmenId.isEmpty() && endTick > nowTick;
    }

    @Nullable
    public String activeOmenId() {
        return activeOmenId;
    }

    @Nullable
    public String activeGodId() {
        return activeGodId;
    }

    @Nullable
    public String dimension() {
        return dimension;
    }

    @Nullable
    public BlockPos origin() {
        return origin;
    }

    public long endTick() {
        return endTick;
    }

    public long lastWorldOmenTick() {
        return lastWorldOmenTick;
    }

    public void start(String omenId, String godId, String dimension, BlockPos origin, long nowTick, long durationTicks) {
        this.activeOmenId = omenId;
        this.activeGodId = godId;
        this.dimension = dimension;
        this.origin = origin.immutable();
        this.endTick = nowTick + Math.max(20L, durationTicks);
        this.lastWorldOmenTick = nowTick;
    }

    public void clearActive() {
        this.activeOmenId = null;
        this.activeGodId = null;
        this.dimension = null;
        this.origin = null;
        this.endTick = 0L;
    }

    public void clearAll() {
        clearActive();
        this.lastWorldOmenTick = 0L;
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        if (activeOmenId != null && !activeOmenId.isEmpty()) {
            tag.putString("OmenId", activeOmenId);
            if (activeGodId != null) tag.putString("GodId", activeGodId);
            if (dimension != null) tag.putString("Dim", dimension);
            if (origin != null) {
                tag.putInt("X", origin.getX());
                tag.putInt("Y", origin.getY());
                tag.putInt("Z", origin.getZ());
            }
            tag.putLong("EndTick", endTick);
        }
        if (lastWorldOmenTick > 0L) {
            tag.putLong("LastWorldOmenTick", lastWorldOmenTick);
        }
        return tag;
    }

    public void load(CompoundTag tag) {
        clearAll();
        if (tag == null || tag.isEmpty()) {
            return;
        }
        if (tag.contains("OmenId", Tag.TAG_STRING)) {
            String raw = tag.getString("OmenId");
            activeOmenId = raw.isEmpty() ? null : raw;
            activeGodId = tag.contains("GodId", Tag.TAG_STRING) ? tag.getString("GodId") : null;
            dimension = tag.contains("Dim", Tag.TAG_STRING) ? tag.getString("Dim") : null;
            if (tag.contains("X")) {
                origin = new BlockPos(tag.getInt("X"), tag.getInt("Y"), tag.getInt("Z"));
            }
            endTick = Math.max(0L, tag.getLong("EndTick"));
        }
        lastWorldOmenTick = Math.max(0L, tag.getLong("LastWorldOmenTick"));
    }
}
