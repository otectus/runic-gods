package com.otectus.runic_gods.worship;

import com.otectus.runic_gods.capability.BlessingState;
import com.otectus.runic_gods.capability.DivineTier;
import com.otectus.runic_gods.data.GodDefinition;
import com.otectus.runic_gods.capability.PlayerDivinityData;
import com.otectus.runic_gods.favor.FavorCalculator;
import com.otectus.runic_gods.time.FakeClock;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Settlement is the half of the transaction that has to be right without a
 * player doing anything, so it is driven here by a fake clock rather than by a
 * live server.
 */
class DecaySettlementTest {

    private static final long HOUR = 3_600_000L;
    private static final long DAY = 24 * HOUR;
    private static final long START = 1_700_000_000_000L;

    private static final FavorSettlement.Policy POLICY =
            new FavorSettlement.Policy(true, 72 * HOUR);

    /**
     * Built through a load rather than by hand: the settlement marker only ever
     * moves forwards, so a fixture dated in the past has to arrive the way a
     * save file does.
     */
    private static PlayerDivinityData bound(float favor, long now) {
        CompoundTag tag = new CompoundTag();
        tag.putInt("SchemaVersion", PlayerDivinityData.CURRENT_SCHEMA);
        tag.putString("ChosenGodId", "runic_gods:test_god");
        tag.putFloat("Favor", favor);
        tag.putLong("LastOfferingEpochMs", now);
        tag.putLong("LastFavorUpdateMs", now);
        tag.putLong("LastSettledEpochMs", now);
        tag.putString("BlessingState", BlessingState.ACTIVE.name());
        tag.putString("CurrentTier", DivineTier.NONE.name());

        PlayerDivinityData data = new PlayerDivinityData();
        data.load(tag);
        return data;
    }

    private static PlayerDivinityData unbound(long now) {
        CompoundTag tag = new CompoundTag();
        tag.putInt("SchemaVersion", PlayerDivinityData.CURRENT_SCHEMA);
        tag.putLong("LastFavorUpdateMs", now);
        tag.putLong("LastSettledEpochMs", now);
        tag.putString("BlessingState", BlessingState.UNBOUND.name());
        tag.putString("CurrentTier", DivineTier.NONE.name());

        PlayerDivinityData data = new PlayerDivinityData();
        data.load(tag);
        return data;
    }

    @Test
    void aLongOnlineIdleChargesEveryElapsedDay() {
        FakeClock clock = new FakeClock(0L, START);
        GodDefinition god = WorshipTestGods.god(2.0, 72);
        PlayerDivinityData data = bound(50.0f, clock.currentEpochMs());

        clock.advanceEpochMs(2 * DAY);
        FavorSettlement.settle(data, god, clock.currentEpochMs(), false, POLICY);

        assertEquals(46.0f, data.getFavor(), 0.001f);
        assertEquals(clock.currentEpochMs(), data.getLastSettledEpochMs());
    }

    @Test
    void severalSettlementsInOneTickChargeOnce() {
        FakeClock clock = new FakeClock(0L, START);
        GodDefinition god = WorshipTestGods.god(2.0, 72);
        PlayerDivinityData data = bound(50.0f, clock.currentEpochMs());

        clock.advanceEpochMs(DAY);
        long now = clock.currentEpochMs();
        FavorSettlement.settle(data, god, now, false, POLICY);
        FavorSettlement.settle(data, god, now, false, POLICY);
        FavorSettlement.settle(data, god, now, false, POLICY);

        assertEquals(48.0f, data.getFavor(), 0.001f);
    }

    @Test
    void offlineTimeIsChargedOnceOnTheNextSettlementAndCappedByPolicy() {
        FakeClock clock = new FakeClock(0L, START);
        GodDefinition god = WorshipTestGods.god(2.0, 72);
        PlayerDivinityData data = bound(50.0f, clock.currentEpochMs());

        // Ten days away, but the policy only ever charges the last 72 hours.
        clock.advanceEpochMs(10 * DAY);
        FavorSettlement.settle(data, god, clock.currentEpochMs(), false, POLICY);

        assertEquals(44.0f, data.getFavor(), 0.001f);

        // The forgiven time must not come back on the following settlement.
        FavorSettlement.settle(data, god, clock.currentEpochMs(), false, POLICY);
        assertEquals(44.0f, data.getFavor(), 0.001f);
    }

    @Test
    void anActivePrayerPausesDecayAndPausedTimeIsNeverChargedLater() {
        FakeClock clock = new FakeClock(0L, START);
        GodDefinition god = WorshipTestGods.god(2.0, 72);
        PlayerDivinityData data = bound(50.0f, clock.currentEpochMs());

        clock.advanceEpochMs(DAY);
        FavorSettlement.settle(data, god, clock.currentEpochMs(), true, POLICY);
        assertEquals(50.0f, data.getFavor(), 0.001f);

        clock.advanceEpochMs(DAY);
        FavorSettlement.settle(data, god, clock.currentEpochMs(), false, POLICY);
        assertEquals(48.0f, data.getFavor(), 0.001f);
    }

    @Test
    void aClockCorrectedBackwardsChargesNothingAndRefundsNothing() {
        FakeClock clock = new FakeClock(0L, START);
        GodDefinition god = WorshipTestGods.god(2.0, 72);
        PlayerDivinityData data = bound(50.0f, clock.currentEpochMs());

        clock.rewindEpochMs(5 * DAY);
        FavorSettlement.settle(data, god, clock.currentEpochMs(), false, POLICY);

        assertEquals(50.0f, data.getFavor(), 0.001f);
        assertEquals(START, data.getLastSettledEpochMs(), "the marker must never move backwards");
    }

    @Test
    void aLapsedOfferingWindowHaltsTheBlessingWithNoPlayerAction() {
        FakeClock clock = new FakeClock(0L, START);
        GodDefinition god = WorshipTestGods.god(0.0, 24);
        PlayerDivinityData data = bound(50.0f, clock.currentEpochMs());

        clock.advanceEpochMs(25 * HOUR);
        FavorSettlement.Outcome outcome =
                FavorSettlement.settle(data, god, clock.currentEpochMs(), false, POLICY);

        assertEquals(BlessingState.ACTIVE, outcome.oldState());
        assertEquals(BlessingState.HALTED, data.getBlessingState());
    }

    @Test
    void oneSettlementMayCrossSeveralTierThresholds() {
        FakeClock clock = new FakeClock(0L, START);
        GodDefinition god = WorshipTestGods.god(30.0, 720);
        PlayerDivinityData data = bound(95.0f, clock.currentEpochMs());

        assertEquals(DivineTier.ASCENDANT, FavorCalculator.computeTier(god, data.getFavor()));

        clock.advanceEpochMs(3 * DAY);
        FavorSettlement.settle(data, god, clock.currentEpochMs(), false, POLICY);

        assertEquals(5.0f, data.getFavor(), 0.001f);
        assertEquals(DivineTier.NONE, FavorCalculator.computeTier(god, data.getFavor()));
    }

    @Test
    void favorNeverFallsBelowZeroHoweverLongTheGap() {
        FakeClock clock = new FakeClock(0L, START);
        GodDefinition god = WorshipTestGods.god(100.0, 72);
        PlayerDivinityData data = bound(5.0f, clock.currentEpochMs());

        clock.advanceEpochMs(3 * DAY);
        FavorSettlement.settle(data, god, clock.currentEpochMs(), false, POLICY);

        assertEquals(0.0f, data.getFavor(), 0.001f);
        assertTrue(Float.isFinite(data.getFavor()));
    }

    @Test
    void anUnboundPlayerIsNotCharged() {
        FakeClock clock = new FakeClock(0L, START);
        PlayerDivinityData data = unbound(clock.currentEpochMs());

        clock.advanceEpochMs(5 * DAY);
        FavorSettlement.settle(data, null, clock.currentEpochMs(), false, POLICY);

        assertEquals(0.0f, data.getFavor(), 0.001f);
        assertEquals(BlessingState.UNBOUND, data.getBlessingState());
    }
}
