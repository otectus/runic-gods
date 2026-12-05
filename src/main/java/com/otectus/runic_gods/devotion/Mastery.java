package com.otectus.runic_gods.devotion;

import com.otectus.runic_gods.capability.DivineTier;
import net.minecraft.nbt.CompoundTag;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * What a player has achieved with one god, kept apart from favor. Losing favor
 * weakens blessings; it never takes back a completed feat, an earned title, a
 * discovered lore entry or a first victory. Unbinding keeps it too, so a player
 * who returns to a god finds their history waiting.
 */
public final class Mastery {

    private static final int MAX_OBJECTIVES = 32;

    private final Map<String, Integer> objectives = new LinkedHashMap<>();
    private int contracts;
    private int vowsKept;
    private int vowsBroken;
    private boolean feat;
    private boolean grandfathered;
    private long featAtEpochMs;
    private int offerings;
    private int prayers;
    private int avatarVictories;
    private int flawlessVictories;
    private int highestTier;

    public void objectiveCompleted(String objectiveId) {
        if (objectives.size() < MAX_OBJECTIVES || objectives.containsKey(objectiveId)) {
            objectives.merge(objectiveId, 1, Integer::sum);
        }
    }

    public int completions(String objectiveId) {
        return objectives.getOrDefault(objectiveId, 0);
    }

    public int totalObjectives() {
        return objectives.values().stream().mapToInt(Integer::intValue).sum();
    }

    public void contractCompleted() {
        contracts++;
    }

    public void vowKept() {
        vowsKept++;
    }

    public void vowBroken() {
        vowsBroken++;
    }

    public void unlockFeat(long nowMs, boolean grandfather) {
        if (!feat) {
            feat = true;
            featAtEpochMs = nowMs;
            grandfathered = grandfather;
        }
    }

    public void offering() {
        offerings++;
    }

    public void prayer() {
        prayers++;
    }

    public void avatarVictory(boolean flawless) {
        avatarVictories++;
        if (flawless) {
            flawlessVictories++;
        }
    }

    public void noteTier(DivineTier tier) {
        highestTier = Math.max(highestTier, tier.getLevel());
    }

    public int contracts() {
        return contracts;
    }

    public int vowsKept() {
        return vowsKept;
    }

    public int vowsBroken() {
        return vowsBroken;
    }

    public boolean feat() {
        return feat;
    }

    public boolean grandfathered() {
        return grandfathered;
    }

    public long featAtEpochMs() {
        return featAtEpochMs;
    }

    public int offerings() {
        return offerings;
    }

    public int prayers() {
        return prayers;
    }

    public int avatarVictories() {
        return avatarVictories;
    }

    public int flawlessVictories() {
        return flawlessVictories;
    }

    public int highestTier() {
        return highestTier;
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        CompoundTag done = new CompoundTag();
        objectives.forEach(done::putInt);
        tag.put("Objectives", done);
        tag.putInt("Contracts", contracts);
        tag.putInt("VowsKept", vowsKept);
        tag.putInt("VowsBroken", vowsBroken);
        tag.putBoolean("Feat", feat);
        tag.putBoolean("Grandfathered", grandfathered);
        tag.putLong("FeatAt", featAtEpochMs);
        tag.putInt("Offerings", offerings);
        tag.putInt("Prayers", prayers);
        tag.putInt("AvatarVictories", avatarVictories);
        tag.putInt("FlawlessVictories", flawlessVictories);
        tag.putInt("HighestTier", highestTier);
        return tag;
    }

    public static Mastery load(CompoundTag tag) {
        Mastery m = new Mastery();
        CompoundTag done = tag.getCompound("Objectives");
        for (String key : done.getAllKeys()) {
            if (m.objectives.size() < MAX_OBJECTIVES) {
                m.objectives.put(key, Math.max(0, done.getInt(key)));
            }
        }
        m.contracts = Math.max(0, tag.getInt("Contracts"));
        m.vowsKept = Math.max(0, tag.getInt("VowsKept"));
        m.vowsBroken = Math.max(0, tag.getInt("VowsBroken"));
        m.feat = tag.getBoolean("Feat");
        m.grandfathered = tag.getBoolean("Grandfathered");
        m.featAtEpochMs = tag.getLong("FeatAt");
        m.offerings = Math.max(0, tag.getInt("Offerings"));
        m.prayers = Math.max(0, tag.getInt("Prayers"));
        m.avatarVictories = Math.max(0, tag.getInt("AvatarVictories"));
        m.flawlessVictories = Math.max(0, tag.getInt("FlawlessVictories"));
        m.highestTier = Math.max(0, Math.min(4, tag.getInt("HighestTier")));
        return m;
    }
}
