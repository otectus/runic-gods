package com.otectus.runic_gods.worship;

import com.otectus.runic_gods.capability.BlessingState;
import com.otectus.runic_gods.capability.DivineTier;
import com.otectus.runic_gods.capability.PlayerDivinityData;
import com.otectus.runic_gods.data.GodDefinition;
import com.otectus.runic_gods.favor.FavorCalculator;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The transaction's rules, tested at the layer that does not need a live
 * server: validation runs against a request and a capability, so it is exercised
 * directly. Committing a transaction needs a ServerPlayer and belongs to the
 * GameTest layer.
 */
class WorshipServiceTest {

    private static PlayerDivinityData boundPlayer(BlessingState state) {
        PlayerDivinityData data = new PlayerDivinityData();
        data.setChosenGodId("runic_gods:test_god");
        data.setBlessingState(state);
        return data;
    }

    private static WorshipRequest request(Float delta, Float absolute, String godId, BlessingState state,
                                          boolean markOffering, boolean markPrayer) {
        return new WorshipRequest(null, WorshipCause.ADMIN_COMMAND, delta, absolute, godId, state,
                markOffering, markPrayer, false, false, false, false);
    }

    @Test
    void favorIsClampedToTheDefinitionsOwnRange() {
        GodDefinition god = WorshipTestGods.god(2.0, 72, 10, 35, 70, 95);

        // The default cap is 100: a little headroom above the ascendant threshold.
        assertEquals(0.0f, FavorCalculator.clamp(-40.0f, god), 0.001f);
        assertEquals(100.0f, FavorCalculator.clamp(4000.0f, god), 0.001f);
        assertEquals(42.0f, FavorCalculator.clamp(42.0f, god), 0.001f);

        // A pack with higher thresholds is never capped below its own top tier.
        GodDefinition steep = WorshipTestGods.god(2.0, 72, 20, 70, 140, 190);
        assertEquals(190.0f, FavorCalculator.clamp(4000.0f, steep), 0.001f);
    }

    @Test
    void aNonFiniteFavorIsRejectedRatherThanClamped() {
        PlayerDivinityData data = boundPlayer(BlessingState.ACTIVE);

        assertNotNull(WorshipService.validate(request(Float.NaN, null, null, null, false, false), data));
        assertNotNull(WorshipService.validate(
                request(Float.POSITIVE_INFINITY, null, null, null, false, false), data));
        assertNotNull(WorshipService.validate(
                request(null, Float.NEGATIVE_INFINITY, null, null, false, false), data));

        assertEquals(WorshipRejection.Reason.NON_FINITE_FAVOR,
                WorshipService.validate(request(Float.NaN, null, null, null, false, false), data).reason());
    }

    @Test
    void aNonFiniteFavorNeverReachesTheStoredValue() {
        PlayerDivinityData data = boundPlayer(BlessingState.ACTIVE);
        data.setFavor(25.0f);

        data.setFavor(Float.NaN);
        data.addFavor(Float.POSITIVE_INFINITY);

        assertEquals(25.0f, data.getFavor(), 0.001f);
    }

    @Test
    void anIllegalStateTransitionIsRejected() {
        PlayerDivinityData data = boundPlayer(BlessingState.UNBOUND_COOLDOWN);

        WorshipRejection rejection = WorshipService.validate(
                request(null, null, null, BlessingState.ACTIVE, false, false), data);

        assertNotNull(rejection);
        assertEquals(WorshipRejection.Reason.ILLEGAL_TRANSITION, rejection.reason());
    }

    @Test
    void aLegalStateTransitionPassesValidation() {
        PlayerDivinityData data = boundPlayer(BlessingState.HALTED);

        assertNull(WorshipService.validate(
                request(null, null, null, BlessingState.ACTIVE, false, false), data));
    }

    @Test
    void prayerAndOfferingRequireABinding() {
        PlayerDivinityData unbound = new PlayerDivinityData();

        assertEquals(WorshipRejection.Reason.NOT_BOUND,
                WorshipService.validate(request(1.0f, null, null, null, false, true), unbound).reason());
        assertEquals(WorshipRejection.Reason.NOT_BOUND,
                WorshipService.validate(request(1.0f, null, null, null, true, false), unbound).reason());
    }

    @Test
    void aRejectedTransactionConsumesNothing() {
        PlayerDivinityData data = boundPlayer(BlessingState.UNBOUND_COOLDOWN);
        data.setFavor(30.0f);
        data.setLastOfferingEpochMs(1_700_000_000_000L);
        data.setLastPrayerEpochMs(1_700_000_111_000L);
        long marker = data.getLastSettledEpochMs();

        WorshipRejection rejection = WorshipService.validate(
                request(Float.NaN, null, null, BlessingState.ACTIVE, false, false), data);
        assertNotNull(rejection);

        assertEquals(30.0f, data.getFavor(), 0.001f);
        assertEquals(1_700_000_000_000L, data.getLastOfferingEpochMs());
        assertEquals(1_700_000_111_000L, data.getLastPrayerEpochMs());
        assertEquals(marker, data.getLastSettledEpochMs(), "validation must not settle");
        assertEquals(BlessingState.UNBOUND_COOLDOWN, data.getBlessingState());
    }

    @Test
    void aRejectedResultReportsNoChangeAndNoEvents() {
        WorshipResult result = WorshipResult.rejected(
                WorshipRejection.of(WorshipRejection.Reason.NOT_BOUND),
                "runic_gods:test_god", 12.0f, DivineTier.INITIATE, BlessingState.ACTIVE, false);

        assertFalse(result.accepted());
        assertFalse(result.tierChanged());
        assertFalse(result.stateChanged());
        assertFalse(result.effectsChanged());
        assertTrue(result.eventsEmitted().isEmpty());
        assertEquals(result.oldFavor(), result.newFavor(), 0.0f);
    }

    @Test
    void theTierIsDerivedFromFavorAndNotFromTheStoredValue() {
        GodDefinition god = WorshipTestGods.god(2.0, 72, 10, 35, 70, 95);
        PlayerDivinityData data = boundPlayer(BlessingState.ACTIVE);

        // A save claiming ASCENDANT with 12 favor derives INITIATE regardless.
        data.setCurrentTier(DivineTier.ASCENDANT);
        data.setFavor(12.0f);

        assertEquals(DivineTier.INITIATE, FavorCalculator.computeTier(god, data.getFavor()));
        assertSame(DivineTier.NONE, FavorCalculator.computeTier(null, data.getFavor()));
    }

    @Test
    void everyUnboundStateAllowsNoDivineTier() {
        GodDefinition god = WorshipTestGods.god(2.0, 72);
        assertEquals(DivineTier.ASCENDANT, FavorCalculator.computeTier(god, 95.0f));
        // A missing definition is the only input the tier derivation needs to drop to NONE.
        assertEquals(DivineTier.NONE, FavorCalculator.computeTier(null, 95.0f));
    }

    @Test
    void theTransitionTableRefusesResurrectingACooldown() {
        assertTrue(BlessingTransitions.isLegal(BlessingState.ACTIVE, BlessingState.HALTED));
        assertTrue(BlessingTransitions.isLegal(BlessingState.HALTED, BlessingState.ACTIVE));
        assertTrue(BlessingTransitions.isLegal(BlessingState.MISSING_DEITY, BlessingState.ACTIVE));
        assertTrue(BlessingTransitions.isLegal(BlessingState.UNBOUND, BlessingState.ACTIVE));

        assertFalse(BlessingTransitions.isLegal(BlessingState.UNBOUND_COOLDOWN, BlessingState.ACTIVE));
        assertFalse(BlessingTransitions.isLegal(BlessingState.UNBOUND, BlessingState.HALTED));
        assertFalse(BlessingTransitions.isLegal(BlessingState.UNBOUND, BlessingState.MISSING_DEITY));
        assertFalse(BlessingTransitions.isLegal(null, BlessingState.ACTIVE));
    }
}
