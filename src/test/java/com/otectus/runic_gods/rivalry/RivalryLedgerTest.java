package com.otectus.runic_gods.rivalry;

import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Regional standing is earned only by explicit acts, bounded per player per
 * region per day, fades without new acts, and never grows without limit.
 */
class RivalryLedgerTest {

    private static final String KHELR = "runic_gods:khelr";
    private static final String MERIDIAN = "runic_gods:meridian";

    @Test
    void regionsAre512BlockSquaresPerDimension() {
        assertEquals("minecraft:overworld@0,0", RivalryLedger.region("minecraft:overworld", new BlockPos(511, 64, 0)));
        assertEquals("minecraft:overworld@1,-1", RivalryLedger.region("minecraft:overworld", new BlockPos(512, 64, -1)));
        assertFalse(RivalryLedger.region("minecraft:the_nether", BlockPos.ZERO)
                .equals(RivalryLedger.region("minecraft:overworld", BlockPos.ZERO)));
    }

    @Test
    void onePlayerAddsAtMostTheDailyCapToARegion() {
        RivalryLedger ledger = new RivalryLedger();
        UUID player = UUID.randomUUID();
        for (int i = 0; i < RivalryLedger.DAILY_CAP; i++) {
            assertTrue(ledger.record("r", KHELR, player, RivalryLedger.Act.RIVAL_VICTORY, 100L));
        }
        assertFalse(ledger.record("r", KHELR, player, RivalryLedger.Act.RIVAL_VICTORY, 100L), "the daily cap leaked");
        assertTrue(ledger.record("elsewhere", KHELR, player, RivalryLedger.Act.RIVAL_VICTORY, 100L),
                "the cap is per region");
        assertTrue(ledger.record("r", KHELR, UUID.randomUUID(), RivalryLedger.Act.RIVAL_VICTORY, 100L),
                "the cap is per player");
        assertTrue(ledger.record("r", KHELR, player, RivalryLedger.Act.RIVAL_VICTORY, 100L + RivalryLedger.DAY_TICKS),
                "a new day restores the share");
        assertEquals(RivalryLedger.DAILY_CAP + 2, ledger.standing("r", KHELR).victories());
    }

    @Test
    void standingFadesWithoutNewActs() {
        RivalryLedger ledger = new RivalryLedger();
        ledger.record("r", KHELR, UUID.randomUUID(), RivalryLedger.Act.RIVAL_VICTORY, 0L);
        RivalryLedger.Standing standing = ledger.standing("r", KHELR);

        assertEquals(3.0, standing.pointsAt(0L), 1e-9);
        assertEquals(1.5, standing.pointsAt(RivalryLedger.HALF_LIFE_TICKS), 1e-9);
        assertEquals(0.75, standing.pointsAt(RivalryLedger.HALF_LIFE_TICKS * 2), 1e-9);
    }

    @Test
    void pressureIsWeightedByRivalryAndCapped() {
        RivalryLedger ledger = new RivalryLedger();
        for (int i = 0; i < 3; i++) {
            ledger.record("r", MERIDIAN, UUID.randomUUID(), RivalryLedger.Act.RIVAL_VICTORY, 0L);
        }
        assertEquals(9.0 / RivalryLedger.FULL_PRESSURE, ledger.pressure("r", Map.of(MERIDIAN, 1.0), 0L), 1e-9);
        assertEquals(4.5 / RivalryLedger.FULL_PRESSURE, ledger.pressure("r", Map.of(MERIDIAN, 0.5), 0L), 1e-9);
        assertEquals(0.0, ledger.pressure("other", Map.of(MERIDIAN, 1.0), 0L), 1e-9);

        for (int i = 0; i < 30; i++) {
            ledger.record("r", MERIDIAN, UUID.randomUUID(), RivalryLedger.Act.RIVAL_VICTORY, 0L);
        }
        assertEquals(1.0, ledger.pressure("r", Map.of(MERIDIAN, 1.0), 0L), 1e-9);
    }

    @Test
    void aPairReconcilesOncePerDay() {
        RivalryLedger ledger = new RivalryLedger();
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();

        assertTrue(ledger.reconcile(a, b, 1000L));
        assertFalse(ledger.reconcile(b, a, 2000L), "the same pair reconciled twice in a day");
        assertTrue(ledger.reconcile(a, b, 1000L + RivalryLedger.RECONCILIATION_COOLDOWN_TICKS));
    }

    @Test
    void theLedgerStaysBounded() {
        RivalryLedger ledger = new RivalryLedger();
        UUID player = UUID.randomUUID();
        for (int i = 0; i < RivalryLedger.MAX_REGIONS + 50; i++) {
            ledger.record("r" + i, KHELR, player, RivalryLedger.Act.RECONCILIATION, i);
        }
        assertEquals(RivalryLedger.MAX_REGIONS, ledger.regionCount());
        assertEquals(0, ledger.standing("r0", KHELR).reconciliations(), "the oldest region was kept");
        assertEquals(1, ledger.standing("r" + (RivalryLedger.MAX_REGIONS + 49), KHELR).reconciliations());
    }

    @Test
    void standingSurvivesASave() {
        RivalryLedger ledger = new RivalryLedger();
        UUID a = UUID.randomUUID();
        ledger.record("r", KHELR, a, RivalryLedger.Act.RIVAL_VICTORY, 50L);
        ledger.reconcile(a, UUID.randomUUID(), 50L);

        RivalryLedger loaded = new RivalryLedger();
        loaded.load(ledger.save());

        assertEquals(1, loaded.standing("r", KHELR).victories());
        assertEquals(3.0, loaded.standing("r", KHELR).pointsAt(50L), 1e-9);
        assertEquals(1, loaded.regionCount());
    }
}
