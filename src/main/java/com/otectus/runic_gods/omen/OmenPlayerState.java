package com.otectus.runic_gods.omen;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Per-player divine omen cooldowns and active manifestation state.
 * Keeps omens atmospheric, bounded, and non-spammy across logins and restarts.
 */
public final class OmenPlayerState {

    @Nullable
    private String activeOmenId;
    @Nullable
    private String activeGodId;
    private long activeUntilTick;
    private long lastOmenTick;
    private final Map<String, Long> perOmenCooldowns = new LinkedHashMap<>();

    @Nullable
    public String activeOmenId() {
        return activeOmenId;
    }

    @Nullable
    public String activeGodId() {
        return activeGodId;
    }

    public long activeUntilTick() {
        return activeUntilTick;
    }

    public long lastOmenTick() {
        return lastOmenTick;
    }

    public boolean hasActiveOmen(long nowTick) {
        return activeOmenId != null && !activeOmenId.isEmpty() && activeUntilTick > nowTick;
    }

    public void activate(String omenId, String godId, long nowTick, long durationTicks, long cooldownTicks) {
        this.activeOmenId = omenId;
        this.activeGodId = godId;
        this.activeUntilTick = nowTick + Math.max(20L, durationTicks);
        this.lastOmenTick = nowTick;
        this.perOmenCooldowns.put(omenId, nowTick + Math.max(durationTicks, cooldownTicks));
    }

    public void clearActive() {
        this.activeOmenId = null;
        this.activeGodId = null;
        this.activeUntilTick = 0L;
    }

    public boolean isOnCooldown(String omenId, long nowTick) {
        return perOmenCooldowns.getOrDefault(omenId, 0L) > nowTick;
    }

    public void clearAll() {
        clearActive();
        lastOmenTick = 0L;
        perOmenCooldowns.clear();
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        if (activeOmenId != null && !activeOmenId.isEmpty()) {
            tag.putString("ActiveOmen", activeOmenId);
            if (activeGodId != null) {
                tag.putString("ActiveGod", activeGodId);
            }
            tag.putLong("ActiveUntil", activeUntilTick);
        }
        if (lastOmenTick > 0L) {
            tag.putLong("LastOmenTick", lastOmenTick);
        }
        if (!perOmenCooldowns.isEmpty()) {
            CompoundTag cd = new CompoundTag();
            perOmenCooldowns.forEach(cd::putLong);
            tag.put("Cooldowns", cd);
        }
        return tag;
    }

    public void load(CompoundTag tag) {
        clearAll();
        if (tag == null || tag.isEmpty()) {
            return;
        }
        if (tag.contains("ActiveOmen", Tag.TAG_STRING)) {
            String raw = tag.getString("ActiveOmen");
            activeOmenId = raw.isEmpty() ? null : raw;
            activeGodId = tag.contains("ActiveGod", Tag.TAG_STRING) ? tag.getString("ActiveGod") : null;
            activeUntilTick = Math.max(0L, tag.getLong("ActiveUntil"));
        }
        lastOmenTick = Math.max(0L, tag.getLong("LastOmenTick"));
        if (tag.contains("Cooldowns", Tag.TAG_COMPOUND)) {
            CompoundTag cd = tag.getCompound("Cooldowns");
            for (String key : cd.getAllKeys()) {
                perOmenCooldowns.put(key, cd.getLong(key));
            }
        }
    }

    public void copyFrom(OmenPlayerState other) {
        load(other.save());
    }
}
