package com.otectus.runic_gods.boss;

import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class ParticipationLedgerTest {

    private static final float BOSS_MAX_HEALTH = 400.0f; // bar sits at 4 damage (1%), support at 8

    @Test
    void threshold_isAShareOfMaxHealthWithAFloor() {
        assertEquals(4.0f, ParticipationLedger.threshold(BOSS_MAX_HEALTH), 0.001f);
        assertEquals(ParticipationLedger.MIN_DAMAGE_ABSOLUTE,
                ParticipationLedger.threshold(4.0f), 0.001f);
    }

    @Test
    void damageAccumulatesPerPlayer() {
        ParticipationLedger ledger = new ParticipationLedger();
        UUID fighter = UUID.randomUUID();

        ledger.record(fighter, 12.0f);
        ledger.record(fighter, 9.0f);

        assertEquals(21.0f, ledger.damageBy(fighter), 0.001f);
        assertEquals(21.0f, ledger.total(), 0.001f);
    }

    @Test
    void nonPositiveDamageIsIgnored() {
        ParticipationLedger ledger = new ParticipationLedger();
        UUID fighter = UUID.randomUUID();

        ledger.record(fighter, 0.0f);
        ledger.record(fighter, -5.0f);
        ledger.record(null, 30.0f);

        assertTrue(ledger.isEmpty());
    }

    @Test
    void onlyPlayersOverTheBarQualify() {
        ParticipationLedger ledger = new ParticipationLedger();
        UUID fighter = UUID.randomUUID();
        UUID tourist = UUID.randomUUID();
        UUID bystander = UUID.randomUUID();

        ledger.record(fighter, 250.0f);
        ledger.record(tourist, 3.0f);

        assertTrue(ledger.qualifies(fighter, BOSS_MAX_HEALTH));
        assertFalse(ledger.qualifies(tourist, BOSS_MAX_HEALTH));
        assertFalse(ledger.qualifies(bystander, BOSS_MAX_HEALTH),
                "a player who never hit the boss is never a participant");
        assertEquals(1, ledger.qualifying(BOSS_MAX_HEALTH).size());
        assertEquals(fighter, ledger.qualifying(BOSS_MAX_HEALTH).get(0));
    }

    @Test
    void exactlyTheThresholdCounts() {
        ParticipationLedger ledger = new ParticipationLedger();
        UUID fighter = UUID.randomUUID();

        ledger.record(fighter, ParticipationLedger.threshold(BOSS_MAX_HEALTH));

        assertTrue(ledger.qualifies(fighter, BOSS_MAX_HEALTH));
    }

    @Test
    void spectatorsAndCreativePlayersAreNeverRewarded() {
        ParticipationLedger ledger = new ParticipationLedger();
        UUID spectator = UUID.randomUUID();
        UUID builder = UUID.randomUUID();
        UUID fighter = UUID.randomUUID();
        ledger.record(spectator, 300.0f);
        ledger.record(builder, 300.0f);
        ledger.record(fighter, 300.0f);

        assertFalse(ledger.isRewardable(spectator, BOSS_MAX_HEALTH, true, false));
        assertFalse(ledger.isRewardable(builder, BOSS_MAX_HEALTH, false, true));
        assertTrue(ledger.isRewardable(fighter, BOSS_MAX_HEALTH, false, false));
    }

    @Test
    void roundTripsThroughNbt() {
        ParticipationLedger ledger = new ParticipationLedger();
        UUID fighter = UUID.randomUUID();
        ledger.record(fighter, 42.5f);

        CompoundTag tag = new CompoundTag();
        ledger.save(tag);
        ParticipationLedger restored = new ParticipationLedger();
        restored.load(tag);

        assertEquals(42.5f, restored.damageBy(fighter), 0.001f);
        assertTrue(restored.qualifies(fighter, BOSS_MAX_HEALTH));
    }

    @Test
    void aHealerQualifiesWithoutDealingDamage() {
        ParticipationLedger ledger = new ParticipationLedger();
        UUID healer = UUID.randomUUID();
        ledger.recordSupport(healer, ParticipationLedger.supportThreshold(BOSS_MAX_HEALTH) - 0.5f);
        assertFalse(ledger.qualifies(healer, BOSS_MAX_HEALTH), "a token heal counted as support");
        ledger.recordSupport(healer, 1.0f);
        assertTrue(ledger.qualifies(healer, BOSS_MAX_HEALTH), "a real healer was not a participant");
    }

    @Test
    void eligibilityAlsoNeedsPresence() {
        ParticipationLedger ledger = new ParticipationLedger();
        UUID fighter = UUID.randomUUID();
        ledger.record(fighter, 100.0f);
        assertFalse(ledger.eligible(fighter, BOSS_MAX_HEALTH, 0.01f, 200), "no presence was required");
        ledger.recordPresence(fighter, 200, 1_000L);
        assertTrue(ledger.eligible(fighter, BOSS_MAX_HEALTH, 0.01f, 200));
        assertEquals(1_000L, ledger.lastSeen(fighter));
    }

    @Test
    void everyContributionRoundTrips() {
        ParticipationLedger ledger = new ParticipationLedger();
        UUID player = UUID.randomUUID();
        ledger.recordSupport(player, 9.0f);
        ledger.recordPresence(player, 400, 77L);
        ledger.recordTaken(player, 3.5f);
        CompoundTag tag = new CompoundTag();
        ledger.save(tag);
        ParticipationLedger restored = new ParticipationLedger();
        restored.load(tag);
        assertEquals(9.0f, restored.supportBy(player), 0.001f);
        assertEquals(400, restored.presenceTicks(player));
        assertEquals(77L, restored.lastSeen(player));
        assertEquals(3.5f, restored.takenBy(player), 0.001f);
    }
}
