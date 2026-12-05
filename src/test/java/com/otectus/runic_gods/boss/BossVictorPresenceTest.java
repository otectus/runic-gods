package com.otectus.runic_gods.boss;

import com.otectus.runic_gods.TestBootstrap;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Ensures fast avatar kills by fighters inside the arena still qualify for
 * rewards while out-of-arena snipers and late tourists in long fights do not.
 */
class BossVictorPresenceTest {

    static {
        TestBootstrap.ensure();
    }

    @Test
    void fastKillsClampRequiredPresenceWithOneSecondFloor() {
        assertEquals(0, GodBossEntity.effectiveRequiredPresence(0, 100));
        assertEquals(20, GodBossEntity.effectiveRequiredPresence(200, 1));
        assertEquals(60, GodBossEntity.effectiveRequiredPresence(200, 60));
        assertEquals(200, GodBossEntity.effectiveRequiredPresence(200, 500));
    }

    @Test
    void fastKillFighterQualifiesWhileOutOfArenaSniperDoesNot() {
        float maxHealth = 400.0f;
        ParticipationLedger ledger = new ParticipationLedger();
        UUID fighter = UUID.randomUUID();
        UUID sniper = UUID.randomUUID();

        ledger.record(fighter, 400.0f);
        ledger.recordPresence(fighter, 20, 100L);
        ledger.record(sniper, 400.0f); // shot from outside arena: 0 presence

        int required = GodBossEntity.effectiveRequiredPresence(200, 10);
        assertTrue(ledger.eligible(fighter, maxHealth, 0.01f, required));
        assertFalse(ledger.eligible(sniper, maxHealth, 0.01f, required));
    }
}
