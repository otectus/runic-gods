package com.otectus.runic_gods.offering;

import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * RG-12: diminishing returns are per accepted unit and per category, so a bulk
 * offering is worth exactly its units offered one at a time, an exhausted
 * category refuses instead of consuming for nothing, and the ledger stays bounded.
 */
class OfferingLedgerTest {

    private static final String KEY = OfferingLedger.key("runic_gods:viren", "tag:runic_gods:offerings/common");
    private static final long HALF_LIFE = 72_000L;

    @Test
    void aBulkOfferingEqualsTheSameUnitsOneByOne() {
        OfferingLedger bulk = new OfferingLedger();
        OfferingLedger.Valuation all = OfferingLedger.value(bulk.count(KEY, 0L, HALF_LIFE), 12, 0.4, 0.8, 0.05);
        bulk.record(KEY, all.accepted(), 0L, HALF_LIFE);

        OfferingLedger split = new OfferingLedger();
        double total = 0.0;
        int accepted = 0;
        for (int i = 0; i < 12; i++) {
            OfferingLedger.Valuation one = OfferingLedger.value(split.count(KEY, 0L, HALF_LIFE), 1, 0.4, 0.8, 0.05);
            total += one.total();
            accepted += one.accepted();
            split.record(KEY, one.accepted(), 0L, HALF_LIFE);
        }

        assertEquals(all.accepted(), accepted, "splitting changed how many units were accepted");
        assertEquals(all.total(), total, 1.0e-9, "splitting a stack changed its value");
        assertEquals(bulk.count(KEY, 0L, HALF_LIFE), split.count(KEY, 0L, HALF_LIFE), 1.0e-9);
    }

    @Test
    void unitsStopOnceTheyWouldBeWorthLessThanTheMinimum() {
        // 0.4 * 0.8^n >= 0.05 holds for n <= 9: ten units, never the eleventh.
        OfferingLedger.Valuation valuation = OfferingLedger.value(0.0, 64, 0.4, 0.8, 0.05);
        assertEquals(10, valuation.accepted());
        assertEquals(0, OfferingLedger.value(10.0, 64, 0.4, 0.8, 0.05).accepted(),
                "an exhausted category still accepted a unit");
    }

    @Test
    void countsHalveAfterEachHalfLife() {
        OfferingLedger ledger = new OfferingLedger();
        ledger.record(KEY, 8.0, 0L, HALF_LIFE);
        assertEquals(4.0, ledger.count(KEY, HALF_LIFE, HALF_LIFE), 1.0e-9);
        assertEquals(2.0, ledger.count(KEY, 2 * HALF_LIFE, HALF_LIFE), 1.0e-9);
        // A clock that went backwards decays nothing and grows nothing.
        assertEquals(8.0, ledger.count(KEY, -5L, HALF_LIFE), 1.0e-9);
    }

    @Test
    void recoveryTimeIsWhenTheNextUnitIsWorthTheMinimumAgain() {
        double count = 20.0;
        long wait = OfferingLedger.recoveryTime(count, 0.4, 0.8, 0.05, HALF_LIFE);
        assertTrue(wait > 0L);
        double recovered = OfferingLedger.decayed(count, 0L, wait, HALF_LIFE);
        assertEquals(1, OfferingLedger.value(recovered, 1, 0.4, 0.8, 0.05).accepted(),
                "after the promised wait the next unit was still refused");
        assertEquals(0L, OfferingLedger.recoveryTime(0.0, 0.4, 0.8, 0.05, HALF_LIFE));
        assertEquals(Long.MAX_VALUE, OfferingLedger.recoveryTime(0.0, 0.01, 0.8, 0.05, HALF_LIFE),
                "a unit worth less than the minimum when fresh can never recover");
    }

    @Test
    void theCapTrimsUnitsThatWouldEarnNothing() {
        // Units worth 1.0, 0.8, 0.64...: 1.5 favor of headroom needs two of them.
        assertEquals(2, OfferingLedger.unitsToReach(0.0, 10, 1.0, 0.8, 1.5));
        assertEquals(10, OfferingLedger.unitsToReach(0.0, 10, 1.0, 0.8, 100.0));
        assertEquals(1, OfferingLedger.unitsToReach(0.0, 10, 1.0, 0.8, 0.0));
    }

    @Test
    void theLedgerIsBoundedAndForgetsSpentCounts() {
        OfferingLedger ledger = new OfferingLedger();
        for (int i = 0; i < OfferingLedger.MAX_CATEGORIES + 40; i++) {
            ledger.record("runic_gods:viren|item:" + i, 1.0, 0L, HALF_LIFE);
        }
        assertEquals(OfferingLedger.MAX_CATEGORIES, ledger.size());
        // Far enough in the future every count decays below the forget threshold.
        ledger.record(KEY, 1.0, 40 * HALF_LIFE, HALF_LIFE);
        assertEquals(1, ledger.size());
    }

    @Test
    void saveLoadAndRebaseKeepCounts() {
        OfferingLedger ledger = new OfferingLedger();
        ledger.record(KEY, 3.0, 1_000L, HALF_LIFE);
        CompoundTag tag = ledger.save();

        OfferingLedger loaded = new OfferingLedger();
        loaded.load(tag);
        assertEquals(3.0, loaded.count(KEY, 1_000L, HALF_LIFE), 1.0e-9);

        // A switch to an epoch-millisecond clock keeps the count, not the old time base.
        loaded.rebase(1_700_000_000_000L);
        assertEquals(3.0, loaded.count(KEY, 1_700_000_000_000L, 43_200_000L), 1.0e-9);
    }
}
