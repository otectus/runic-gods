package com.otectus.runic_gods.encounter;

import com.otectus.runic_gods.boss.ability.SpellBounds;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SpellBoundsTest {
    @Test
    void malformedSpellWeightsCannotOverflowTheSelectionBudget() {
        assertEquals(0, SpellBounds.eligibleWeight(-1, 16, 1));
        int maximum = SpellBounds.eligibleWeight(Integer.MAX_VALUE, 16, 1);
        assertEquals(1_000_000, maximum);
        assertTrue((long) maximum * SpellBounds.MAX_POOL_ENTRIES < Integer.MAX_VALUE);
    }

    @Test
    void spellRangesAndLevelsHaveFiniteRuntimeBounds() {
        assertEquals(0, SpellBounds.eligibleWeight(1, Double.NaN, 1));
        assertEquals(0, SpellBounds.eligibleWeight(1, Double.POSITIVE_INFINITY, 1));
        assertEquals(0, SpellBounds.eligibleWeight(1, -20, 1));
        assertEquals(0, SpellBounds.eligibleWeight(1, 3000, 2500.0 * 2500));
        assertEquals(1, SpellBounds.eligibleWeight(1, 16, 256));
        assertEquals(1, SpellBounds.level(Integer.MIN_VALUE));
        assertEquals(1000, SpellBounds.level(Integer.MAX_VALUE));
    }
}
