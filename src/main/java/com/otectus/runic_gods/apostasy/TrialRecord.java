package com.otectus.runic_gods.apostasy;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * A departure trial, persisted with the player so a restart, a logout or a
 * dimension change resumes it instead of losing it.
 *
 * Time is {@code elapsedActiveTicks} of the current phase, advanced only while
 * the trial is ACTIVE and its player is online, so a pause costs nothing and a
 * stalled server cannot fast-forward a phase. Every transition is idempotent:
 * a finished trial carries its {@code completionReceipt} and never finishes twice.
 */
public final class TrialRecord {

    public enum Status {
        /** Shown, not begun. Never persisted as live. */
        PREVIEW,
        ACTIVE,
        /** The player is away; summons are gone and the phase restarts on return. */
        PAUSED,
        SUCCEEDED,
        FAILED,
        CANCELED,
        /** The trial's god or phase can no longer be run; the player keeps their god until recovered. */
        RECOVERY_REQUIRED;

        public boolean live() {
            return this == ACTIVE || this == PAUSED;
        }

        public String key() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    public static final int MAX_SUMMONS = 16;

    private final UUID trialId;
    private final String abandonedGodId;
    @Nullable
    private final String monumentDimension;
    @Nullable
    private final BlockPos monumentPos;
    private final long definitionRevision;
    /** The phase 3 finale, fixed when the trial starts so the preview stays true. */
    private final TrialFinale finale;
    private int phase;
    private long elapsedActiveTicks;
    private int objectiveProgress;
    private final List<UUID> ownedSummons = new ArrayList<>();
    private Status status;
    @Nullable
    private String completionReceipt;
    /** Ticks before the current phase's dangers begin: the telegraph after a start or a resume. */
    private int warmupTicks;
    private int deaths;
    private final CompoundTag data;

    public TrialRecord(UUID trialId, String abandonedGodId, @Nullable String monumentDimension,
                       @Nullable BlockPos monumentPos, long definitionRevision, TrialFinale finale) {
        this.trialId = trialId;
        this.abandonedGodId = abandonedGodId;
        this.monumentDimension = monumentDimension;
        this.monumentPos = monumentPos;
        this.definitionRevision = definitionRevision;
        this.finale = finale == null ? TrialFinale.LEGACY : finale;
        this.phase = 1;
        this.status = Status.ACTIVE;
        this.data = new CompoundTag();
    }

    public UUID trialId() { return trialId; }
    public String abandonedGodId() { return abandonedGodId; }
    @Nullable public String monumentDimension() { return monumentDimension; }
    @Nullable public BlockPos monumentPos() { return monumentPos; }
    public long definitionRevision() { return definitionRevision; }
    public TrialFinale finale() { return finale; }
    public int phase() { return phase; }
    public long elapsedActiveTicks() { return elapsedActiveTicks; }
    public int objectiveProgress() { return objectiveProgress; }
    public List<UUID> ownedSummons() { return ownedSummons; }
    public Status status() { return status; }
    @Nullable public String completionReceipt() { return completionReceipt; }
    public int warmupTicks() { return warmupTicks; }
    public int deaths() { return deaths; }
    /** Phase-specific state: a route's waypoint, a sequence, a gamble's outcome. */
    public CompoundTag data() { return data; }

    /** Starts {@code next} from its beginning, with a telegraph before anything dangerous happens. */
    public void enterPhase(int next, int telegraphTicks) {
        phase = next;
        elapsedActiveTicks = 0L;
        objectiveProgress = 0;
        ownedSummons.clear();
        warmupTicks = Math.max(0, telegraphTicks);
        for (String key : List.copyOf(data.getAllKeys())) {
            data.remove(key);
        }
    }

    /** Restarts the current phase, keeping its count of deaths. */
    public void restartPhase(int telegraphTicks) {
        int keptDeaths = deaths;
        CompoundTag keep = data.copy();
        enterPhase(phase, telegraphTicks);
        deaths = keptDeaths;
        // A route keeps its waypoint and a gamble its outcome: restarting must not reroll them.
        for (String key : keep.getAllKeys()) {
            if (key.startsWith("Seeded")) data.put(key, keep.get(key));
        }
    }

    public void tick(int ticks) {
        if (warmupTicks > 0) {
            warmupTicks = Math.max(0, warmupTicks - ticks);
        } else {
            elapsedActiveTicks += ticks;
        }
    }

    public void addProgress(int amount) {
        objectiveProgress = Math.max(0, objectiveProgress + amount);
    }

    public void resetProgress() {
        objectiveProgress = 0;
    }

    public void died() {
        deaths++;
    }

    public void pause() {
        if (status == Status.ACTIVE) {
            status = Status.PAUSED;
            ownedSummons.clear();
        }
    }

    public void resume(int telegraphTicks) {
        if (status == Status.PAUSED) {
            status = Status.ACTIVE;
            restartPhase(telegraphTicks);
        }
    }

    /** Ends the trial once; a second call with any outcome is ignored. @return true when this call ended it */
    public boolean finish(Status outcome, String receipt) {
        if (!status.live() && status != Status.RECOVERY_REQUIRED) {
            return false;
        }
        status = outcome;
        completionReceipt = receipt;
        ownedSummons.clear();
        return true;
    }

    public void requireRecovery(String reason) {
        if (status.live()) {
            status = Status.RECOVERY_REQUIRED;
            completionReceipt = "recovery:" + reason;
            ownedSummons.clear();
        }
    }

    public void addSummon(UUID id) {
        if (ownedSummons.size() < MAX_SUMMONS) ownedSummons.add(id);
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putUUID("Id", trialId);
        tag.putString("God", abandonedGodId);
        if (monumentDimension != null && monumentPos != null) {
            tag.putString("MonumentDim", monumentDimension);
            tag.put("MonumentPos", NbtUtils.writeBlockPos(monumentPos));
        }
        tag.putLong("Revision", definitionRevision);
        tag.putString("Finale", finale.key());
        tag.putInt("Phase", phase);
        tag.putLong("Elapsed", elapsedActiveTicks);
        tag.putInt("Progress", objectiveProgress);
        ListTag summons = new ListTag();
        for (UUID id : ownedSummons) summons.add(NbtUtils.createUUID(id));
        tag.put("Summons", summons);
        tag.putString("Status", status.name());
        if (completionReceipt != null) tag.putString("Receipt", completionReceipt);
        tag.putInt("Warmup", warmupTicks);
        tag.putInt("Deaths", deaths);
        tag.put("Data", data.copy());
        return tag;
    }

    @Nullable
    public static TrialRecord load(CompoundTag tag) {
        if (!tag.hasUUID("Id") || tag.getString("God").isEmpty()) {
            return null;
        }
        BlockPos pos = null;
        if (tag.contains("MonumentPos", Tag.TAG_INT_ARRAY)) {
            pos = NbtUtils.readBlockPos(tag, "MonumentPos").orElse(null);
        } else if (tag.contains("MonumentPos", Tag.TAG_COMPOUND)) {
            CompoundTag legacy = tag.getCompound("MonumentPos");
            pos = new BlockPos(legacy.getInt("X"), legacy.getInt("Y"), legacy.getInt("Z"));
        }
        TrialFinale finale = TrialFinale.parse(tag.getString("Finale"));
        TrialRecord record = new TrialRecord(tag.getUUID("Id"), tag.getString("God"),
                tag.contains("MonumentDim") ? tag.getString("MonumentDim") : null, pos, tag.getLong("Revision"),
                finale == null ? TrialFinale.LEGACY : finale);
        record.phase = Math.max(1, Math.min(3, tag.getInt("Phase")));
        record.elapsedActiveTicks = Math.max(0L, tag.getLong("Elapsed"));
        record.objectiveProgress = Math.max(0, tag.getInt("Progress"));
        ListTag summons = tag.getList("Summons", Tag.TAG_INT_ARRAY);
        for (int i = 0; i < summons.size() && i < MAX_SUMMONS; i++) {
            record.ownedSummons.add(NbtUtils.loadUUID(summons.get(i)));
        }
        try {
            record.status = Status.valueOf(tag.getString("Status"));
        } catch (IllegalArgumentException e) {
            record.status = Status.RECOVERY_REQUIRED;
        }
        record.completionReceipt = tag.contains("Receipt") ? tag.getString("Receipt") : null;
        record.warmupTicks = Math.max(0, tag.getInt("Warmup"));
        record.deaths = Math.max(0, tag.getInt("Deaths"));
        record.data.merge(tag.getCompound("Data"));
        return record;
    }
}
