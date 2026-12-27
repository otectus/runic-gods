package com.otectus.runic_gods.item;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Per-player unlocked Divine Weapon Attunement tiers keyed by canonical god id.
 * Tiers: 0 = Unattuned, 1 = Devoted, 2 = Exalted, 3 = Ascendant.
 * Attunement bonuses apply only while the player is actively aligned with that
 * weapon's deity, so divine armaments reward sustained devotion without becoming
 * mandatory universal best-in-slot gear.
 */
public final class AttunementState {

    public static final int MAX_TIER = 3;

    private final Map<String, Integer> tiers = new LinkedHashMap<>();

    public int tier(String godId) {
        return tiers.getOrDefault(godId, 0);
    }

    public boolean setTier(String godId, int tier) {
        int clamped = Math.max(0, Math.min(MAX_TIER, tier));
        int prev = tier(godId);
        if (clamped == prev) {
            return false;
        }
        if (clamped == 0) {
            tiers.remove(godId);
        } else {
            tiers.put(godId, clamped);
        }
        return true;
    }

    public Map<String, Integer> allTiers() {
        return Collections.unmodifiableMap(tiers);
    }

    public void clearAll() {
        tiers.clear();
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        if (!tiers.isEmpty()) {
            CompoundTag map = new CompoundTag();
            tiers.forEach(map::putInt);
            tag.put("Tiers", map);
        }
        return tag;
    }

    public void load(CompoundTag tag) {
        clearAll();
        if (tag == null || tag.isEmpty()) {
            return;
        }
        if (tag.contains("Tiers", Tag.TAG_COMPOUND)) {
            CompoundTag map = tag.getCompound("Tiers");
            for (String key : map.getAllKeys()) {
                int val = Math.max(0, Math.min(MAX_TIER, map.getInt(key)));
                if (val > 0) {
                    tiers.put(key, val);
                }
            }
        }
    }

    public void copyFrom(AttunementState other) {
        load(other.save());
    }
}
