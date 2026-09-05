package com.otectus.runic_gods.encounter;

import com.otectus.runic_gods.boss.encounter.EncounterScaling;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The party curve stays bounded, and health always outgrows damage. */
class EncounterScalingTest {

    @Test
    void aSoloFightIsUnscaled() {
        assertEquals(1.0, EncounterScaling.healthMultiplier(1), 1.0E-9);
        assertEquals(1.0, EncounterScaling.damageMultiplier(1), 1.0E-9);
        assertEquals(1.0, EncounterScaling.healthMultiplier(0), 1.0E-9);
    }

    @Test
    void aPartyOfFourMatchesTheCurve() {
        double expected = 1.0 + 0.55 * Math.pow(3, 0.75);
        assertEquals(expected, EncounterScaling.healthMultiplier(4), 1.0E-9);
    }

    @Test
    void damageGrowsSlowerThanHealth() {
        for (int n = 2; n <= 12; n++) {
            assertTrue(EncounterScaling.damageMultiplier(n) < EncounterScaling.healthMultiplier(n),
                    "damage outgrew health at n=" + n);
        }
    }

    @Test
    void bothCurvesAreMonotonic() {
        for (int n = 1; n < 12; n++) {
            assertTrue(EncounterScaling.healthMultiplier(n + 1) > EncounterScaling.healthMultiplier(n),
                    "health multiplier not monotonic at n=" + n);
            assertTrue(EncounterScaling.damageMultiplier(n + 1) > EncounterScaling.damageMultiplier(n),
                    "damage multiplier not monotonic at n=" + n);
        }
    }
}
