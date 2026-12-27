package com.otectus.runic_gods.prayer;

import com.otectus.runic_gods.TestBootstrap;
import com.otectus.runic_gods.capability.BlessingState;
import com.otectus.runic_gods.capability.DivineTier;
import com.otectus.runic_gods.capability.PlayerDivinityData;
import com.otectus.runic_gods.state.BlessingStateMachine;
import com.otectus.runic_gods.worship.WorshipCause;
import com.otectus.runic_gods.worship.WorshipService;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Prayer completion, at the layer where the 0.2.0 bugs actually lived: the
 * commit was not idempotent, the tier was not recomputed, and no event was ever
 * posted. Committing through a ServerPlayer belongs to the GameTest layer.
 */
class PrayerCompletionTest {

    static {
        TestBootstrap.ensure();
    }

    private static final UUID PLAYER_ID = UUID.randomUUID();
    private static final BlockPos MONUMENT = new BlockPos(100, 64, 200);
    private static final String GOD_ID = "runic_gods:test_god";

    private static PrayerSession session(long startTick) {
        return new PrayerSession(PLAYER_ID, Level.OVERWORLD, MONUMENT, UUID.nameUUIDFromBytes("monument".getBytes()), GOD_ID, startTick, 10);
    }

    @Test
    void completionIsIdempotentByNonce() {
        PrayerSession session = session(0L);

        assertTrue(PrayerManager.claimCompletion(session), "the first commit must win");
        assertFalse(PrayerManager.claimCompletion(session), "a repeated commit must grant nothing");
        assertFalse(PrayerManager.claimCompletion(session));
    }

    @Test
    void eachSessionCarriesItsOwnNonce() {
        assertNotEquals(session(0L).getNonce(), session(0L).getNonce());
    }

    @Test
    void aSecondSessionStillCommitsAfterTheFirstIsConsumed() {
        PrayerSession first = session(0L);
        PrayerSession second = session(400L);

        assertTrue(PrayerManager.claimCompletion(first));
        assertTrue(PrayerManager.claimCompletion(second));
    }

    @Test
    void completionLandsExactlyOnTheExpectedTick() {
        PrayerSession session = session(1000L);

        assertEquals(1200L, session.getExpectedCompletionTick());
        assertFalse(session.isComplete(1199L));
        assertTrue(session.isComplete(1200L));
    }

    @Test
    void theTierIsRecomputedFromTheSameCommitThatAddsTheFavor() {
        PlayerDivinityData data = new PlayerDivinityData();
        data.setChosenGodId(GOD_ID);
        data.setBlessingState(BlessingState.ACTIVE);
        data.setFavor(9.0f);

        var god = com.otectus.runic_gods.data.GodDefinition.fromJson(
                net.minecraft.resources.ResourceLocation.parse(GOD_ID),
                com.google.gson.JsonParser.parseString("""
                        {"id": "runic_gods:test_god",
                         "favor": {"decay_per_day": 1.0,
                                   "thresholds": {"initiate": 10, "devout": 35, "exalted": 70, "ascendant": 95}}}
                        """).getAsJsonObject()).orElseThrow();

        BlessingStateMachine.Outcome outcome = BlessingStateMachine.onPrayerCompleted(data, god, 1.0f);

        assertEquals(10.0f, outcome.favor(), 0.001f);
        assertEquals(DivineTier.INITIATE, outcome.tier(),
                "the tier must follow the favor within the same commit");
    }

    @Test
    void aPrayerThatCrossesAThresholdEmitsExactlyOneEventPairInOrder() {
        List<String> events = WorshipService.plannedEvents(
                WorshipCause.PRAYER, DivineTier.NONE, DivineTier.INITIATE, true);

        assertEquals(List.of("PrayerCompleteEvent", "TierChangeEvent"), events);
    }

    @Test
    void aPrayerThatCrossesNoThresholdEmitsOnlyThePrayerEvent() {
        List<String> events = WorshipService.plannedEvents(
                WorshipCause.PRAYER, DivineTier.INITIATE, DivineTier.INITIATE, true);

        assertEquals(List.of("PrayerCompleteEvent"), events);
    }

    @Test
    void aTierChangeWithNoDefinitionPostsNothing() {
        assertTrue(WorshipService.plannedEvents(
                WorshipCause.DECAY_SETTLE, DivineTier.DEVOUT, DivineTier.NONE, false).isEmpty());
    }
}
