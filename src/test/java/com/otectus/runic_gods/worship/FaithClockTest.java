package com.otectus.runic_gods.worship;

import com.otectus.runic_gods.TestBootstrap;
import com.otectus.runic_gods.capability.BlessingState;
import com.otectus.runic_gods.capability.ClockState;
import com.otectus.runic_gods.capability.PlayerDivinityData;
import com.otectus.runic_gods.config.MaintenanceClock;
import com.otectus.runic_gods.config.ProgressionProfile;
import com.otectus.runic_gods.data.GodDefinition;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * RG-08: clock semantics. Online deadlines advance only with play, a stall or a
 * wall-clock jump cannot fast-forward them, and a profile switch carries each
 * remaining duration across - capped at the new profile's full length - rather
 * than reinterpreting the stored number.
 */
class FaithClockTest {

    static {
        TestBootstrap.ensure();
    }

    private static final long HOUR_MS = 3_600_000L;
    private static final long HOUR_TICKS = 72_000L;
    private static final long NOW = 1_700_000_000_000L;

    private final GodDefinition god = WorshipTestGods.god(2.0, 72);
    private final FaithPolicy adventurer = FaithPolicy.adventurer(1.0, true);
    private final FaithPolicy classic = FaithPolicy.classic(1.0, 21, 72, true);

    @Test
    void sampling_countsOnlyPlayAndBoundsEachStep() {
        ClockState clock = new ClockState();
        clock.beginSampling(1_000L);
        assertEquals(100L, clock.sample(1_100L, false));
        // A stall of a day is not a day of play.
        assertEquals(ClockState.MAX_SAMPLE_STEP, clock.sample(1_100L + 24 * HOUR_TICKS, false));
        // A server tick that went backwards counts nothing.
        assertEquals(0L, clock.sample(500L, false));
        clock.stopSampling();
        assertFalse(clock.sampling());
        // After a logout the next sample only starts the clock again.
        assertEquals(0L, clock.sample(9_999_999L, false));
        assertEquals(100L + ClockState.MAX_SAMPLE_STEP, clock.onlineTicks());
    }

    @Test
    void prayingPausesTheGraceWindow() {
        ClockState clock = new ClockState();
        clock.renewGrace(HOUR_TICKS);
        clock.beginSampling(0L);
        clock.sample(1_000L, true);
        assertEquals(HOUR_TICKS, clock.graceRemaining(), "a prayer shrank the grace window");
        clock.sample(2_000L, false);
        assertEquals(HOUR_TICKS - 1_000L, clock.graceRemaining());
    }

    @Test
    void realTimeToOnline_carriesRemainingTimeCappedAtTheNewProfile() {
        PlayerDivinityData data = bound();
        data.getClock().setMode(MaintenanceClock.REAL_TIME);
        // 70 of 72 grace hours remain; Adventurer grace is 8 hours of play.
        data.setLastOfferingEpochMs(NOW - 2 * HOUR_MS);
        // 20 real days of faith cooldown remain; Adventurer's is 30 minutes.
        data.setApostasyCooldownEndMs(NOW + 20 * 24 * HOUR_MS);
        // 10 real minutes of curse remain.
        data.setLatentCurseEndMs(NOW + 10 * 60_000L);

        assertTrue(FaithClock.convertIfNeeded(data, god, adventurer, NOW));

        assertEquals(MaintenanceClock.ONLINE, data.getClock().mode());
        assertEquals(8 * HOUR_TICKS, data.getClock().graceRemaining());
        assertEquals(30 * 60_000L, data.faithCooldownRemainingMs(NOW));
        assertEquals(10 * 60_000L, data.curseRemainingMs(NOW));
        assertFalse(FaithClock.convertIfNeeded(data, god, adventurer, NOW), "a second settlement converted again");
    }

    @Test
    void onlineToRealTime_carriesRemainingTime() {
        PlayerDivinityData data = bound();
        data.getClock().setMode(MaintenanceClock.ONLINE);
        data.getClock().renewGrace(2 * HOUR_TICKS);
        data.getClock().setFaithCooldownEnd(data.getClock().onlineTicks() + 600L);

        assertTrue(FaithClock.convertIfNeeded(data, god, classic, NOW));

        assertEquals(MaintenanceClock.REAL_TIME, data.getClock().mode());
        assertEquals(2 * HOUR_MS, FaithClock.graceRemainingMs(data, god, NOW));
        assertEquals(30_000L, data.faithCooldownRemainingMs(NOW));
    }

    @Test
    void anExpiredCurseStaysExpiredAcrossASwitch() {
        PlayerDivinityData data = bound();
        data.getClock().setMode(MaintenanceClock.REAL_TIME);
        data.setLatentCurseEndMs(NOW - 5_000L);

        FaithClock.convertIfNeeded(data, god, adventurer, NOW);

        assertTrue(data.hasCurseRecord(), "the conversion dropped an expired curse before its expiry ran");
        assertEquals(0L, data.curseRemainingMs(NOW), "an expired curse came back to life");
    }

    @Test
    void prayerCooldownIsMeasuredInPlay() {
        PlayerDivinityData data = bound();
        data.getClock().markPrayer();
        long cooldownSeconds = god.worship().prayer().cooldownSeconds();
        assertEquals(cooldownSeconds, FaithClock.prayerCooldownRemainingSeconds(data, god));
        data.getClock().advanceForTests(cooldownSeconds * 20L);
        assertEquals(0L, FaithClock.prayerCooldownRemainingSeconds(data, god));
    }

    @Test
    void onlineDecayChargesPlayOnly() {
        PlayerDivinityData data = bound();
        data.getClock().setMode(MaintenanceClock.ONLINE);
        data.setFavor(50.0f);
        data.getClock().renewGrace(100 * HOUR_TICKS);
        FavorSettlement.Policy policy = FavorSettlement.Policy.of(adventurer);

        // A real week passes offline: nothing is charged.
        FavorSettlement.settle(data, god, NOW + 7 * 24 * HOUR_MS, false, policy);
        assertEquals(50.0f, data.getFavor(), 0.0001f);

        // A full day of play charges the god's decay_per_day.
        data.getClock().advanceForTests(FaithClock.ONLINE_DAY_TICKS);
        FavorSettlement.settle(data, god, NOW + 8 * 24 * HOUR_MS, false, policy);
        assertEquals(48.0f, data.getFavor(), 0.0001f);
    }

    @Test
    void profileResolution_autoKeepsAnUpgradedWorldOnClassic() {
        assertEquals(ProgressionProfile.ADVENTURER, FaithPolicy.resolve(false).profile());
        assertEquals(ProgressionProfile.CLASSIC, FaithPolicy.resolve(true).profile());
        assertEquals(MaintenanceClock.REAL_TIME, FaithPolicy.resolve(true).clock());
        assertTrue(FaithPolicy.resolve(true).offlineDecay());
        assertFalse(FaithPolicy.resolve(false).offlineDecay());
    }

    @Test
    void aSchemaTwoSaveLoadsOnTheRealTimeClock() {
        PlayerDivinityData legacy = new PlayerDivinityData();
        CompoundTag tag = legacy.save();
        tag.putInt("SchemaVersion", 2);
        tag.remove("Clock");
        tag.putString("ChosenGodId", "runic_gods:test_god");

        PlayerDivinityData loaded = new PlayerDivinityData();
        loaded.load(tag);

        assertEquals(2, loaded.getLoadedSchema());
        assertEquals(MaintenanceClock.REAL_TIME, loaded.getClock().mode());
        assertTrue(loaded.hasWorshipHistory());
    }

    @Test
    void aFutureSaveIsKeptVerbatimAndRefusesMutation() {
        CompoundTag future = new PlayerDivinityData().save();
        future.putInt("SchemaVersion", PlayerDivinityData.CURRENT_SCHEMA + 5);
        future.putString("SomethingNew", "kept");

        PlayerDivinityData loaded = new PlayerDivinityData();
        loaded.load(future);

        assertTrue(loaded.isFutureSchema());
        assertEquals(future, loaded.save(), "a newer save was not written back unchanged");
        WorshipRejection rejection = WorshipService.validate(
                WorshipRequest.addFavor(null, WorshipCause.ADMIN_COMMAND, 1.0f), loaded);
        assertNotNull(rejection);
        assertEquals(WorshipRejection.Reason.FUTURE_SCHEMA, rejection.reason());
    }

    private PlayerDivinityData bound() {
        PlayerDivinityData data = new PlayerDivinityData();
        data.setChosenGodId("runic_gods:test_god");
        data.setBlessingState(BlessingState.ACTIVE);
        return data;
    }
}
