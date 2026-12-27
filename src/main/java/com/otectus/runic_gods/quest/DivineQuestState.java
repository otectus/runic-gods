package com.otectus.runic_gods.quest;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * Per-player divine quest state persisted inside {@code PlayerDivinityData}.
 * Tracks at most one active quest chain stage at a time, completed quest IDs,
 * and per-quest cooldown end ticks so quests can be safely resumed, abandoned,
 * or repeated without reward duplication.
 */
public final class DivineQuestState {

    @Nullable
    private String activeQuestId;
    private int stageIndex;
    private int stageProgress;
    private long startedTick;
    private final Set<String> completedQuests = new LinkedHashSet<>();
    private final Map<String, Long> cooldownEndTicks = new LinkedHashMap<>();

    @Nullable
    public String activeQuestId() {
        return activeQuestId;
    }

    public int stageIndex() {
        return stageIndex;
    }

    public int stageProgress() {
        return stageProgress;
    }

    public long startedTick() {
        return startedTick;
    }

    public boolean hasActiveQuest() {
        return activeQuestId != null && !activeQuestId.isEmpty();
    }

    public void start(String questId, long nowTick) {
        this.activeQuestId = questId;
        this.stageIndex = 0;
        this.stageProgress = 0;
        this.startedTick = nowTick;
    }

    public void setStage(int stageIndex, int stageProgress) {
        this.stageIndex = Math.max(0, stageIndex);
        this.stageProgress = Math.max(0, stageProgress);
    }

    public void addProgress(int amount) {
        this.stageProgress = Math.max(0, this.stageProgress + amount);
    }

    public void clearActive() {
        this.activeQuestId = null;
        this.stageIndex = 0;
        this.stageProgress = 0;
        this.startedTick = 0L;
    }

    public boolean isCompleted(String questId) {
        return completedQuests.contains(questId);
    }

    public Set<String> completedQuests() {
        return Collections.unmodifiableSet(completedQuests);
    }

    public void markCompleted(String questId, long cooldownEndTick) {
        completedQuests.add(questId);
        if (cooldownEndTick > 0L) {
            cooldownEndTicks.put(questId, cooldownEndTick);
        }
        if (questId.equals(activeQuestId)) {
            clearActive();
        }
    }

    public void setCooldown(String questId, long endTick) {
        if (endTick <= 0L) {
            cooldownEndTicks.remove(questId);
        } else {
            cooldownEndTicks.put(questId, endTick);
        }
    }

    public long cooldownEndTick(String questId) {
        return cooldownEndTicks.getOrDefault(questId, 0L);
    }

    public boolean isOnCooldown(String questId, long nowTick) {
        return cooldownEndTick(questId) > nowTick;
    }

    public void clearAll() {
        clearActive();
        completedQuests.clear();
        cooldownEndTicks.clear();
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        if (activeQuestId != null && !activeQuestId.isEmpty()) {
            tag.putString("ActiveQuest", activeQuestId);
            tag.putInt("StageIndex", stageIndex);
            tag.putInt("StageProgress", stageProgress);
            tag.putLong("StartedTick", startedTick);
        }
        if (!completedQuests.isEmpty()) {
            ListTag list = new ListTag();
            for (String id : completedQuests) {
                list.add(StringTag.valueOf(id));
            }
            tag.put("Completed", list);
        }
        if (!cooldownEndTicks.isEmpty()) {
            CompoundTag cd = new CompoundTag();
            cooldownEndTicks.forEach(cd::putLong);
            tag.put("Cooldowns", cd);
        }
        return tag;
    }

    public void load(CompoundTag tag) {
        clearAll();
        if (tag == null || tag.isEmpty()) {
            return;
        }
        if (tag.contains("ActiveQuest", Tag.TAG_STRING)) {
            String raw = tag.getString("ActiveQuest");
            activeQuestId = raw.isEmpty() ? null : raw;
            stageIndex = Math.max(0, tag.getInt("StageIndex"));
            stageProgress = Math.max(0, tag.getInt("StageProgress"));
            startedTick = Math.max(0L, tag.getLong("StartedTick"));
        }
        if (tag.contains("Completed", Tag.TAG_LIST)) {
            ListTag list = tag.getList("Completed", Tag.TAG_STRING);
            for (int i = 0; i < list.size(); i++) {
                String id = list.getString(i);
                if (!id.isEmpty()) {
                    completedQuests.add(id);
                }
            }
        }
        if (tag.contains("Cooldowns", Tag.TAG_COMPOUND)) {
            CompoundTag cd = tag.getCompound("Cooldowns");
            for (String key : cd.getAllKeys()) {
                cooldownEndTicks.put(key, cd.getLong(key));
            }
        }
    }

    public void copyFrom(DivineQuestState other) {
        load(other.save());
    }
}
