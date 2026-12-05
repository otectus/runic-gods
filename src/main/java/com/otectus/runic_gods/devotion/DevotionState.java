package com.otectus.runic_gods.devotion;

import com.otectus.runic_gods.offering.OfferingLedger;
import net.minecraft.nbt.CompoundTag;
import org.jetbrains.annotations.Nullable;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Everything devotion keeps on a player: progress per objective, the decaying
 * count per objective category, the one active contract and the one active
 * vow, and mastery per god.
 *
 * Progress, contract and vow belong to the current binding and are cleared
 * when it ends; mastery and the chosen title outlive it.
 */
public final class DevotionState {

    public static final int MAX_OBJECTIVES = 64;
    public static final int MAX_GODS = 32;

    /** A contract in progress. Times are server game ticks: a contract is a short timed task. */
    public static final class Contract {
        public final String objective;
        public final long startTick;
        public final long deadlineTick;
        public final long seed;
        public final String dimension;
        public int progress;
        public final int goal;
        public final CompoundTag data;

        public Contract(String objective, long startTick, long deadlineTick, long seed, String dimension, int goal,
                        CompoundTag data) {
            this.objective = objective;
            this.startTick = startTick;
            this.deadlineTick = deadlineTick;
            this.seed = seed;
            this.dimension = dimension;
            this.goal = goal;
            this.data = data;
        }

        /** The share of the contract's time still left at {@code now}, from 0 to 1. */
        public double remainingFraction(long now) {
            long length = Math.max(1L, deadlineTick - startTick);
            return Math.max(0.0, Math.min(1.0, (double) (deadlineTick - now) / length));
        }

        CompoundTag save() {
            CompoundTag tag = new CompoundTag();
            tag.putString("Objective", objective);
            tag.putLong("Start", startTick);
            tag.putLong("Deadline", deadlineTick);
            tag.putLong("Seed", seed);
            tag.putString("Dimension", dimension);
            tag.putInt("Progress", progress);
            tag.putInt("Goal", goal);
            tag.put("Data", data.copy());
            return tag;
        }

        static Contract load(CompoundTag tag) {
            Contract contract = new Contract(tag.getString("Objective"), tag.getLong("Start"), tag.getLong("Deadline"),
                    tag.getLong("Seed"), tag.getString("Dimension"), Math.max(1, tag.getInt("Goal")),
                    tag.getCompound("Data").copy());
            contract.progress = Math.max(0, tag.getInt("Progress"));
            return contract;
        }
    }

    /** A vow being kept. Times are online ticks: a vow is measured in play. */
    public static final class Vow {
        public final String vow;
        public final long startOnline;
        public final long endOnline;
        public final long seed;
        public final CompoundTag data;

        public Vow(String vow, long startOnline, long endOnline, long seed, CompoundTag data) {
            this.vow = vow;
            this.startOnline = startOnline;
            this.endOnline = endOnline;
            this.seed = seed;
            this.data = data;
        }

        CompoundTag save() {
            CompoundTag tag = new CompoundTag();
            tag.putString("Vow", vow);
            tag.putLong("Start", startOnline);
            tag.putLong("End", endOnline);
            tag.putLong("Seed", seed);
            tag.put("Data", data.copy());
            return tag;
        }

        static Vow load(CompoundTag tag) {
            return new Vow(tag.getString("Vow"), tag.getLong("Start"), tag.getLong("End"), tag.getLong("Seed"),
                    tag.getCompound("Data").copy());
        }
    }

    private final LinkedHashMap<String, ObjectiveProgress> progress = new LinkedHashMap<>();
    private final OfferingLedger categories = new OfferingLedger();
    @Nullable
    private Contract contract;
    @Nullable
    private Vow vow;
    private long vowCooldownEnd;
    private final LinkedHashMap<String, Mastery> mastery = new LinkedHashMap<>();
    @Nullable
    private String title;

    public ObjectiveProgress progress(String objectiveKey) {
        ObjectiveProgress existing = progress.get(objectiveKey);
        if (existing != null) {
            return existing;
        }
        ObjectiveProgress created = new ObjectiveProgress();
        progress.put(objectiveKey, created);
        Iterator<String> oldest = progress.keySet().iterator();
        while (progress.size() > MAX_OBJECTIVES && oldest.hasNext()) {
            oldest.next();
            oldest.remove();
        }
        return created;
    }

    @Nullable
    public ObjectiveProgress peek(String objectiveKey) {
        return progress.get(objectiveKey);
    }

    /** Decaying completions per {@code god|category}, for diminishing objective rewards. */
    public OfferingLedger categories() {
        return categories;
    }

    @Nullable
    public Contract contract() {
        return contract;
    }

    public void setContract(@Nullable Contract contract) {
        this.contract = contract;
    }

    @Nullable
    public Vow vow() {
        return vow;
    }

    public void setVow(@Nullable Vow vow) {
        this.vow = vow;
    }

    public long vowCooldownEnd() {
        return vowCooldownEnd;
    }

    public void setVowCooldownEnd(long end) {
        this.vowCooldownEnd = Math.max(0L, end);
    }

    public Mastery mastery(String godId) {
        Mastery existing = mastery.get(godId);
        if (existing != null) {
            return existing;
        }
        Mastery created = new Mastery();
        if (mastery.size() < MAX_GODS) {
            mastery.put(godId, created);
        }
        return created;
    }

    @Nullable
    public Mastery peekMastery(String godId) {
        return mastery.get(godId);
    }

    public Map<String, Mastery> allMastery() {
        return java.util.Collections.unmodifiableMap(mastery);
    }

    @Nullable
    public String title() {
        return title;
    }

    public void setTitle(@Nullable String title) {
        this.title = title;
    }

    /** The binding ended: its progress, contract and vow go; mastery and title stay. */
    public void endBinding() {
        progress.clear();
        categories.clear();
        contract = null;
        vow = null;
    }

    /** An operator's full reset: nothing stays. */
    public void clearAll() {
        endBinding();
        mastery.clear();
        title = null;
        vowCooldownEnd = 0L;
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        CompoundTag objectives = new CompoundTag();
        progress.forEach((key, value) -> objectives.put(key, value.save()));
        tag.put("Objectives", objectives);
        tag.put("Categories", categories.save());
        if (contract != null) {
            tag.put("Contract", contract.save());
        }
        if (vow != null) {
            tag.put("Vow", vow.save());
        }
        tag.putLong("VowCooldownEnd", vowCooldownEnd);
        CompoundTag masteries = new CompoundTag();
        mastery.forEach((key, value) -> masteries.put(key, value.save()));
        tag.put("Mastery", masteries);
        if (title != null) {
            tag.putString("Title", title);
        }
        return tag;
    }

    public void load(CompoundTag tag) {
        progress.clear();
        CompoundTag objectives = tag.getCompound("Objectives");
        for (String key : objectives.getAllKeys()) {
            if (progress.size() < MAX_OBJECTIVES) {
                progress.put(key, ObjectiveProgress.load(objectives.getCompound(key)));
            }
        }
        categories.load(tag.getCompound("Categories"));
        contract = tag.contains("Contract") ? Contract.load(tag.getCompound("Contract")) : null;
        vow = tag.contains("Vow") ? Vow.load(tag.getCompound("Vow")) : null;
        vowCooldownEnd = Math.max(0L, tag.getLong("VowCooldownEnd"));
        mastery.clear();
        CompoundTag masteries = tag.getCompound("Mastery");
        for (String key : masteries.getAllKeys()) {
            if (mastery.size() < MAX_GODS) {
                mastery.put(key, Mastery.load(masteries.getCompound(key)));
            }
        }
        title = tag.contains("Title") ? tag.getString("Title") : null;
    }

    public void copyFrom(DevotionState other) {
        load(other.save());
    }
}
