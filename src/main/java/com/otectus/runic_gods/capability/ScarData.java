package com.otectus.runic_gods.capability;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

import java.util.ArrayList;
import java.util.List;

/**
 * Scars from apostasy: one distinct record per departure, with its source,
 * when (and on which clock) it was taken, its severity, and whether its
 * gameplay penalties are still active. Atonement or a Return cleanses a scar's
 * penalties; the record itself stays as a cosmetic mark of the history.
 * Totals count active scars only and are bounded, so no combination of scars
 * can take everything.
 */
public class ScarData {
    private final List<ScarRecord> scars = new ArrayList<>();
    private long lastApostasyEpochMs;
    /** Devotion completions and kept vows counted towards the next cleansing. */
    private int atonementProgress;

    /** Caps on the summed penalties of every active scar. */
    public static final float MAX_HEALTH_REDUCTION = 0.5f;
    public static final float MAX_XP_PENALTY = 0.9f;
    public static final float MAX_DEATH_PENALTY = 0.9f;
    public static final float MAX_LUCK_REDUCTION = 4.0f;
    public static final float MAX_DURABILITY_PENALTY = 1.0f;

    /**
     * One departure's scar.
     *
     * @param severity  1 for a completed departure, 1.5 for a failed trial
     * @param active    whether its gameplay penalties apply; false once cleansed
     * @param clock     the maintenance clock it was taken on ({@code online} or {@code real_time})
     */
    public record ScarRecord(
            String sourceGodId,
            long timestamp,
            float healthReduction,
            float xpPenalty,
            float deathPenaltyIncrease,
            float luckReduction,
            float durabilityPenalty,
            float severity,
            boolean active,
            String clock
    ) {
        /** The 0.2 shape: an active scar of ordinary severity on the real-time clock. */
        public ScarRecord(String sourceGodId, long timestamp, float healthReduction, float xpPenalty,
                          float deathPenaltyIncrease, float luckReduction, float durabilityPenalty) {
            this(sourceGodId, timestamp, healthReduction, xpPenalty, deathPenaltyIncrease, luckReduction,
                    durabilityPenalty, 1.0f, true, "real_time");
        }

        public ScarRecord cleansed() {
            return new ScarRecord(sourceGodId, timestamp, healthReduction, xpPenalty, deathPenaltyIncrease,
                    luckReduction, durabilityPenalty, severity, false, clock);
        }

        public CompoundTag save() {
            CompoundTag tag = new CompoundTag();
            tag.putString("SourceGod", sourceGodId);
            tag.putLong("Timestamp", timestamp);
            tag.putFloat("HealthReduction", healthReduction);
            tag.putFloat("XpPenalty", xpPenalty);
            tag.putFloat("DeathPenalty", deathPenaltyIncrease);
            tag.putFloat("LuckReduction", luckReduction);
            tag.putFloat("DurabilityPenalty", durabilityPenalty);
            tag.putFloat("Severity", severity);
            tag.putBoolean("Active", active);
            tag.putString("Clock", clock);
            return tag;
        }

        public static ScarRecord load(CompoundTag tag) {
            return new ScarRecord(
                    tag.getString("SourceGod"),
                    tag.getLong("Timestamp"),
                    finite(tag.getFloat("HealthReduction")),
                    finite(tag.getFloat("XpPenalty")),
                    finite(tag.getFloat("DeathPenalty")),
                    finite(tag.getFloat("LuckReduction")),
                    finite(tag.getFloat("DurabilityPenalty")),
                    tag.contains("Severity") ? Math.max(0f, finite(tag.getFloat("Severity"))) : 1.0f,
                    !tag.contains("Active") || tag.getBoolean("Active"),
                    tag.contains("Clock") ? tag.getString("Clock") : "real_time"
            );
        }

        private static float finite(float value) {
            return Float.isFinite(value) ? Math.max(0f, value) : 0f;
        }
    }

    public void addScar(ScarRecord scar) {
        scars.add(scar);
        lastApostasyEpochMs = scar.timestamp();
    }

    /** Cleanses the most recent active scar's penalties; the record remains. @return the scar cleansed, or null */
    @org.jetbrains.annotations.Nullable
    public ScarRecord cleanseMostRecent() {
        for (int i = scars.size() - 1; i >= 0; i--) {
            if (scars.get(i).active()) {
                ScarRecord cleansed = scars.get(i).cleansed();
                scars.set(i, cleansed);
                return cleansed;
            }
        }
        return null;
    }

    /** Cleanses every active scar taken from one god (a Return to that god). @return how many */
    public int cleanseFrom(String godId) {
        String wanted = canonical(godId);
        int cleansed = 0;
        for (int i = 0; i < scars.size(); i++) {
            if (scars.get(i).active() && canonical(scars.get(i).sourceGodId()).equals(wanted)) {
                scars.set(i, scars.get(i).cleansed());
                cleansed++;
            }
        }
        return cleansed;
    }

    /** A 0.2 scar may name its god without the namespace. */
    private static String canonical(String godId) {
        return com.otectus.runic_gods.util.RunicIds.tryResolve(godId, com.otectus.runic_gods.RunicGodsMod.MODID)
                .map(Object::toString).orElse(godId);
    }

    public int getActiveScarCount() {
        if (scars.isEmpty()) {
            return 0;
        }
        int active = 0;
        for (int i = 0, n = scars.size(); i < n; i++) {
            if (scars.get(i).active()) {
                active++;
            }
        }
        return active;
    }

    public int getAtonementProgress() {
        return atonementProgress;
    }

    public void setAtonementProgress(int progress) {
        this.atonementProgress = Math.max(0, progress);
    }

    public void clear() {
        scars.clear();
        lastApostasyEpochMs = 0L;
        atonementProgress = 0;
    }

    public List<ScarRecord> getScars() {
        return List.copyOf(scars);
    }

    public int getScarCount() {
        return scars.size();
    }

    public long getLastApostasyEpochMs() {
        return lastApostasyEpochMs;
    }

    /**
     * Calculate total health reduction from all scars.
     */
    public float getTotalHealthReduction() {
        if (scars.isEmpty()) {
            return 0f;
        }
        double sum = 0;
        for (int i = 0, n = scars.size(); i < n; i++) {
            ScarRecord scar = scars.get(i);
            if (scar.active()) {
                sum += scar.healthReduction();
            }
        }
        return (float) Math.min(MAX_HEALTH_REDUCTION, sum);
    }

    /**
     * Calculate total XP penalty from all scars.
     */
    public float getTotalXpPenalty() {
        if (scars.isEmpty()) {
            return 0f;
        }
        double sum = 0;
        for (int i = 0, n = scars.size(); i < n; i++) {
            ScarRecord scar = scars.get(i);
            if (scar.active()) {
                sum += scar.xpPenalty();
            }
        }
        return (float) Math.min(MAX_XP_PENALTY, sum);
    }

    /**
     * Calculate total death penalty increase from all scars.
     */
    public float getTotalDeathPenalty() {
        if (scars.isEmpty()) {
            return 0f;
        }
        double sum = 0;
        for (int i = 0, n = scars.size(); i < n; i++) {
            ScarRecord scar = scars.get(i);
            if (scar.active()) {
                sum += scar.deathPenaltyIncrease();
            }
        }
        return (float) Math.min(MAX_DEATH_PENALTY, sum);
    }

    /**
     * Calculate total luck reduction from all scars.
     */
    public float getTotalLuckReduction() {
        if (scars.isEmpty()) {
            return 0f;
        }
        double sum = 0;
        for (int i = 0, n = scars.size(); i < n; i++) {
            ScarRecord scar = scars.get(i);
            if (scar.active()) {
                sum += scar.luckReduction();
            }
        }
        return (float) Math.min(MAX_LUCK_REDUCTION, sum);
    }

    /**
     * Calculate total durability penalty from all scars.
     */
    public float getTotalDurabilityPenalty() {
        if (scars.isEmpty()) {
            return 0f;
        }
        double sum = 0;
        for (int i = 0, n = scars.size(); i < n; i++) {
            ScarRecord scar = scars.get(i);
            if (scar.active()) {
                sum += scar.durabilityPenalty();
            }
        }
        return (float) Math.min(MAX_DURABILITY_PENALTY, sum);
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putLong("LastApostasy", lastApostasyEpochMs);

        ListTag scarList = new ListTag();
        for (ScarRecord scar : scars) {
            scarList.add(scar.save());
        }
        tag.put("Scars", scarList);
        tag.putInt("Atonement", atonementProgress);

        return tag;
    }

    public void load(CompoundTag tag) {
        lastApostasyEpochMs = tag.getLong("LastApostasy");
        atonementProgress = Math.max(0, tag.getInt("Atonement"));
        scars.clear();

        ListTag scarList = tag.getList("Scars", Tag.TAG_COMPOUND);
        for (int i = 0; i < scarList.size(); i++) {
            scars.add(ScarRecord.load(scarList.getCompound(i)));
        }
    }

    public void copyFrom(ScarData other) {
        this.scars.clear();
        this.scars.addAll(other.scars);
        this.lastApostasyEpochMs = other.lastApostasyEpochMs;
        this.atonementProgress = other.atonementProgress;
    }
}
