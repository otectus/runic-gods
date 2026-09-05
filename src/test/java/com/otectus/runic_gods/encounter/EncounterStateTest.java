package com.otectus.runic_gods.encounter;

import com.otectus.runic_gods.boss.encounter.EncounterState;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Guards the encounter transition table: only the fight's own edges are legal. */
class EncounterStateTest {

    @Test
    void theCombatLoopIsWalkable() {
        assertLegal(EncounterState.DORMANT, EncounterState.ENGAGE);
        assertLegal(EncounterState.ENGAGE, EncounterState.ATTACK_SELECT);
        assertLegal(EncounterState.ATTACK_SELECT, EncounterState.TELEGRAPH);
        assertLegal(EncounterState.TELEGRAPH, EncounterState.EXECUTE);
        assertLegal(EncounterState.EXECUTE, EncounterState.RECOVERY);
        assertLegal(EncounterState.RECOVERY, EncounterState.REPOSITION);
        assertLegal(EncounterState.REPOSITION, EncounterState.ATTACK_SELECT);
    }

    @Test
    void defensiveAndPhaseEdgesAreLegal() {
        assertLegal(EncounterState.ATTACK_SELECT, EncounterState.DEFENSIVE);
        assertLegal(EncounterState.DEFENSIVE, EncounterState.RECOVERY);

        assertLegal(EncounterState.ENGAGE, EncounterState.PHASE_TRANSITION);
        assertLegal(EncounterState.ATTACK_SELECT, EncounterState.PHASE_TRANSITION);
        assertLegal(EncounterState.RECOVERY, EncounterState.PHASE_TRANSITION);
        assertLegal(EncounterState.PHASE_TRANSITION, EncounterState.ENRAGED);
        assertLegal(EncounterState.ENRAGED, EncounterState.ATTACK_SELECT);
    }

    @Test
    void everyCombatStateCanLeashDisengageAndDie() {
        for (EncounterState state : EncounterState.values()) {
            if (!state.isCombat()) continue;
            assertLegal(state, EncounterState.LEASH_RETURN);
            assertLegal(state, EncounterState.DORMANT);
        }
        assertLegal(EncounterState.LEASH_RETURN, EncounterState.ATTACK_SELECT);

        for (EncounterState state : EncounterState.values()) {
            if (state == EncounterState.DEFEATED) continue;
            assertLegal(state, EncounterState.DEFEATED);
        }
    }

    @Test
    void illegalEdgesAreRefused() {
        assertIllegal(EncounterState.DORMANT, EncounterState.TELEGRAPH);
        assertIllegal(EncounterState.DORMANT, EncounterState.PHASE_TRANSITION);
        assertIllegal(EncounterState.TELEGRAPH, EncounterState.ATTACK_SELECT);
        assertIllegal(EncounterState.ATTACK_SELECT, EncounterState.EXECUTE);

        for (EncounterState state : EncounterState.values()) {
            assertIllegal(EncounterState.DEFEATED, state);
        }
    }

    private static void assertLegal(EncounterState from, EncounterState to) {
        assertTrue(EncounterState.canTransition(from, to), from + " -> " + to + " should be legal");
    }

    private static void assertIllegal(EncounterState from, EncounterState to) {
        assertFalse(EncounterState.canTransition(from, to), from + " -> " + to + " should be refused");
    }
}
