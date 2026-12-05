package com.otectus.runic_gods.encounter;

import com.otectus.runic_gods.boss.encounter.CombatTiming;
import com.otectus.runic_gods.boss.encounter.EncounterState;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CombatTimingTest {
    @Test
    void failedNavigationNeverBypassesItsRepathBudget() {
        for (int remaining = 1; remaining <= 30; remaining++) {
            assertFalse(CombatTiming.shouldRepath(remaining, true, true, true));
        }
        assertTrue(CombatTiming.shouldRepath(0, true, false, false));
        assertTrue(CombatTiming.shouldRepath(0, false, false, true));
        assertFalse(CombatTiming.shouldRepath(0, false, false, false));
    }

    @Test
    void aNewTargetMustBeatBothHoldTimeAndThreatHysteresis() {
        assertFalse(CombatTiming.shouldSwitchTarget(10, 100, CombatTiming.TARGET_HOLD - 1));
        assertFalse(CombatTiming.shouldSwitchTarget(10, 12, CombatTiming.TARGET_HOLD));
        assertTrue(CombatTiming.shouldSwitchTarget(10, 18, CombatTiming.TARGET_HOLD));
    }

    @Test
    void enrageAndMalformedTimingCannotEraseCounterplayOrFreezeAnEncounter() {
        assertEquals(10, CombatTiming.telegraph(0));
        assertEquals(10, CombatTiming.recovery(-40));
        assertEquals(1200, CombatTiming.telegraph(Integer.MAX_VALUE));
        assertEquals(18, CombatTiming.telegraph(18));
    }

    @Test
    void weaponContactHasARecoveryEdgeAndPhaseTransitionsCanDisengage() {
        assertTrue(EncounterState.canTransition(EncounterState.ATTACK_SELECT, EncounterState.RECOVERY));
        assertTrue(EncounterState.canTransition(EncounterState.PHASE_TRANSITION, EncounterState.DORMANT));
        assertTrue(EncounterState.canTransition(EncounterState.ENRAGED, EncounterState.LEASH_RETURN));
        assertTrue(EncounterState.canTransition(EncounterState.LEASH_RETURN, EncounterState.DORMANT));
        assertFalse(EncounterState.canTransition(EncounterState.DEFEATED, EncounterState.DORMANT));
    }
}
