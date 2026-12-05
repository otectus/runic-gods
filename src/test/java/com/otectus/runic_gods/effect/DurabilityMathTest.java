package com.otectus.runic_gods.effect;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class DurabilityMathTest {
    @Test
    void smallUsesAccumulateTheAuthoredProtectionWithoutFreeInfiniteTools() {
        double carry = 0;
        int total = 0;
        for (int i = 0; i < 100; i++) {
            var result = DurabilityMath.scale(1, (double) .9f, carry);
            total += result.damage();
            carry = result.remainder();
        }
        assertEquals(90, total);
        assertEquals(0, carry, 0.00001);
        assertEquals(1, DurabilityMath.scale(1, .01, .99).damage());
    }

    @Test
    void immunityAndNeutralValuesPreserveTheirMeaning() {
        assertEquals(0, DurabilityMath.scale(200, 0, .5).damage());
        assertEquals(200, DurabilityMath.scale(200, 1, .5).damage());
        assertEquals(0, DurabilityMath.scale(-200, .5, 0).damage());
        assertEquals(0, DurabilityMath.scale(0, 4, 0).damage());
    }

    @Test
    void malformedModifiersCannotRepairItemsOrMakeThemUnbreakable() {
        for (double bad : new double[]{Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY, -1}) {
            assertEquals(10, DurabilityMath.scale(10, bad, Double.NaN).damage());
        }
        assertEquals(40, DurabilityMath.scale(10, Double.MAX_VALUE, 0).damage());
        assertEquals(Integer.MAX_VALUE, DurabilityMath.scale(Integer.MAX_VALUE, 4, .9).damage());
        assertEquals(.5, DurabilityMath.scale(1, .5, Double.NaN).remainder());
        assertEquals(.5, DurabilityMath.scale(1, .5, -100).remainder());
    }
}
