package com.otectus.runic_gods.apostasy;

import com.otectus.runic_gods.capability.PlayerDivinityData;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The curse expiry that never ran. Both the tick handler and the manager
 * guarded on {@code hasLatentCurse()}, which the deadline passing flips to
 * false - so the moment expiry became due, the guard skipped it and the curse
 * was never lifted or announced.
 *
 * The guard is now on the metadata, and the transaction that runs the expiry
 * clears that metadata. This tests the decision on the capability, which is
 * exactly what persists.
 */
class CurseExpiryTest {

    private static final long HOUR_MS = 3_600_000L;

    private static PlayerDivinityData cursedUntil(long endMs) {
        PlayerDivinityData data = new PlayerDivinityData();
        data.setLatentCurseEndMs(endMs);
        data.setLastAbandonedGodId("runic_gods:aurex");
        return data;
    }

    @Test
    void anActiveCurseIsNotDueForExpiry() {
        long now = 1_000_000L;
        PlayerDivinityData data = cursedUntil(now + HOUR_MS);

        assertTrue(LatentCurseManager.hasCurseMetadata(data));
        assertFalse(LatentCurseManager.isCurseExpired(data, now));
    }

    @Test
    void aPassedDeadlineIsDueEvenThoughTheCurseNoLongerReadsAsActive() {
        long now = 1_000_000L;
        PlayerDivinityData data = cursedUntil(now - 1L);

        assertTrue(LatentCurseManager.hasCurseMetadata(data),
                "the metadata is what the tick handler must guard on");
        assertTrue(LatentCurseManager.isCurseExpired(data, now));
    }

    @Test
    void expiryFiresExactlyOnce() {
        long now = 1_000_000L;
        PlayerDivinityData data = cursedUntil(now - 1L);

        assertTrue(LatentCurseManager.isCurseExpired(data, now));

        // What the CURSE_EXPIRY transaction commits.
        data.setLatentCurseEndMs(0L);
        data.setLastAbandonedGodId(null);

        assertFalse(LatentCurseManager.hasCurseMetadata(data));
        assertFalse(LatentCurseManager.isCurseExpired(data, now),
                "a second tick would post CurseExpiredEvent again");
        assertFalse(LatentCurseManager.isCurseExpired(data, now + HOUR_MS));
    }

    @Test
    void expiryIsIdempotentAcrossARestart() {
        long now = 1_000_000L;
        PlayerDivinityData data = cursedUntil(now - 1L);
        data.setLatentCurseEndMs(0L);
        data.setLastAbandonedGodId(null);

        CompoundTag saved = data.save();
        PlayerDivinityData reloaded = new PlayerDivinityData();
        reloaded.load(saved);

        assertFalse(LatentCurseManager.hasCurseMetadata(reloaded));
        assertFalse(LatentCurseManager.isCurseExpired(reloaded, now + HOUR_MS),
                "the expiry replays on every restart");
    }

    @Test
    void aCurseSurvivesARestartUntilItsOwnDeadline() {
        long now = 1_000_000L;
        PlayerDivinityData data = cursedUntil(now + HOUR_MS);

        CompoundTag saved = data.save();
        PlayerDivinityData reloaded = new PlayerDivinityData();
        reloaded.load(saved);

        assertTrue(LatentCurseManager.hasCurseMetadata(reloaded));
        assertFalse(LatentCurseManager.isCurseExpired(reloaded, now));
        assertTrue(LatentCurseManager.isCurseExpired(reloaded, now + HOUR_MS));
    }
}
