package com.otectus.runic_gods.apostasy;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The persisted departure trial: it survives a save, pauses and resumes at a
 * telegraphed phase boundary, keeps its seeds across restarts so nothing can
 * be rerolled, and finishes exactly once.
 */
class TrialRecordTest {

    private static TrialRecord fresh() {
        TrialRecord record = new TrialRecord(UUID.randomUUID(), "runic_gods:aurex", "minecraft:overworld",
                new BlockPos(1, 64, 2), 7L, TrialFinale.MEND);
        record.enterPhase(1, 100);
        return record;
    }

    @Test
    void aRecordSurvivesASaveWithEveryField() {
        TrialRecord record = fresh();
        record.tick(100);
        record.tick(40);
        record.addProgress(2);
        record.addSummon(UUID.randomUUID());
        record.died();
        record.data().putLongArray("SeededRoute", new long[]{1L, 2L, 3L});

        TrialRecord loaded = TrialRecord.load(record.save());

        assertNotNull(loaded);
        assertEquals(record.trialId(), loaded.trialId());
        assertEquals("runic_gods:aurex", loaded.abandonedGodId());
        assertEquals(new BlockPos(1, 64, 2), loaded.monumentPos());
        assertEquals("minecraft:overworld", loaded.monumentDimension());
        assertEquals(7L, loaded.definitionRevision());
        assertEquals(TrialFinale.MEND, loaded.finale());
        assertEquals(1, loaded.phase());
        assertEquals(40L, loaded.elapsedActiveTicks());
        assertEquals(2, loaded.objectiveProgress());
        assertEquals(1, loaded.ownedSummons().size());
        assertEquals(1, loaded.deaths());
        assertEquals(TrialRecord.Status.ACTIVE, loaded.status());
        assertEquals(3, loaded.data().getLongArray("SeededRoute").length);
    }

    @Test
    void theTelegraphRunsBeforeThePhaseClock() {
        TrialRecord record = fresh();

        record.tick(60);
        assertEquals(40, record.warmupTicks());
        assertEquals(0L, record.elapsedActiveTicks(), "the phase clock ran during the warning");

        record.tick(40);
        record.tick(20);
        assertEquals(0, record.warmupTicks());
        assertEquals(20L, record.elapsedActiveTicks());
    }

    @Test
    void aPauseDropsSummonsAndAResumeRestartsThePhaseBehindATelegraph() {
        TrialRecord record = fresh();
        record.enterPhase(2, 0);
        record.tick(400);
        record.addSummon(UUID.randomUUID());

        record.pause();
        assertEquals(TrialRecord.Status.PAUSED, record.status());
        assertTrue(record.ownedSummons().isEmpty());

        record.resume(100);
        assertEquals(TrialRecord.Status.ACTIVE, record.status());
        assertEquals(2, record.phase(), "a resume never skips or repeats a phase");
        assertEquals(0L, record.elapsedActiveTicks());
        assertEquals(100, record.warmupTicks());
    }

    @Test
    void aRestartKeepsSeedsAndDeathsButNotProgress() {
        TrialRecord record = fresh();
        record.enterPhase(3, 0);
        record.data().putBoolean("SeededHeads", true);
        record.data().putBoolean("FinaleBegun", true);
        record.addProgress(4);
        record.died();

        record.restartPhase(200);

        assertTrue(record.data().getBoolean("SeededHeads"), "a restart rerolled the gamble");
        assertFalse(record.data().contains("FinaleBegun"));
        assertEquals(0, record.objectiveProgress());
        assertEquals(1, record.deaths());
        assertEquals(200, record.warmupTicks());
    }

    @Test
    void enteringAPhaseClearsTheLastPhasesState() {
        TrialRecord record = fresh();
        record.data().putBoolean("SeededHeads", true);
        record.data().putInt("RingX", 4);

        record.enterPhase(2, 100);

        assertTrue(record.data().isEmpty(), "phase state leaked into the next phase");
    }

    @Test
    void aTrialFinishesOnce() {
        TrialRecord record = fresh();

        assertTrue(record.finish(TrialRecord.Status.SUCCEEDED, "succeeded:a"));
        assertFalse(record.finish(TrialRecord.Status.FAILED, "failed:a"), "a finished trial finished again");
        assertEquals(TrialRecord.Status.SUCCEEDED, record.status());
        assertEquals("succeeded:a", record.completionReceipt());
    }

    @Test
    void aSuspendedTrialCanStillBeClosed() {
        TrialRecord record = fresh();
        record.requireRecovery("god_missing");

        assertEquals(TrialRecord.Status.RECOVERY_REQUIRED, record.status());
        assertFalse(record.status().live(), "a suspended trial still reads as running");
        assertTrue(record.finish(TrialRecord.Status.CANCELED, "recovered:a"));
    }

    @Test
    void aDamagedRecordLoadsSafe() {
        CompoundTag tag = fresh().save();
        tag.putString("Status", "WHATEVER");
        tag.putInt("Phase", 9);
        tag.putString("Finale", "not_a_finale");

        TrialRecord loaded = TrialRecord.load(tag);

        assertNotNull(loaded);
        assertEquals(TrialRecord.Status.RECOVERY_REQUIRED, loaded.status());
        assertEquals(3, loaded.phase());
        assertEquals(TrialFinale.LEGACY, loaded.finale());

        CompoundTag empty = new CompoundTag();
        assertNull(TrialRecord.load(empty));
    }

    @Test
    void summonsAreBounded() {
        TrialRecord record = fresh();
        for (int i = 0; i < TrialRecord.MAX_SUMMONS + 5; i++) {
            record.addSummon(UUID.randomUUID());
        }
        assertEquals(TrialRecord.MAX_SUMMONS, record.ownedSummons().size());
    }

    @Test
    void finalesParseFromData() {
        assertEquals(TrialFinale.ESCORT, TrialFinale.parse("escort"));
        assertEquals(TrialFinale.GROVE, TrialFinale.parse(" GROVE "));
        assertNull(TrialFinale.parse("warden"));
        assertNull(TrialFinale.parse(null));
        assertTrue(TrialFinale.EDICT.survival());
        assertFalse(TrialFinale.MEND.survival());
    }

    @Test
    void hintsPointTheRightWay() {
        assertEquals("n", ApostasyTrialManager.compass(0, -10));
        assertEquals("ne", ApostasyTrialManager.compass(10, -10));
        assertEquals("e", ApostasyTrialManager.compass(10, 0));
        assertEquals("s", ApostasyTrialManager.compass(0, 10));
        assertEquals("w", ApostasyTrialManager.compass(-10, 0));
        assertEquals("nw", ApostasyTrialManager.compass(-10, -10));
    }
}
