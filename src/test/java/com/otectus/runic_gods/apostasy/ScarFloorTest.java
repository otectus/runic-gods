package com.otectus.runic_gods.apostasy;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** No scar combination takes a player below five hearts, or takes anything from one already there. */
class ScarFloorTest {

    @Test
    void aNormalPlayerLosesAtMostHalf() {
        assertEquals(0.3f, ScarEffectHandler.allowedHealthReduction(20f, 0.3f), 1e-6);
        assertEquals(0.5f, ScarEffectHandler.allowedHealthReduction(20f, 0.9f), 1e-6);
    }

    @Test
    void theFloorHoldsWhenSomethingElseAlreadyLoweredHealth() {
        float reduction = ScarEffectHandler.allowedHealthReduction(12f, 0.5f);
        assertEquals(ScarEffectHandler.HEALTH_FLOOR, 12f * (1f - reduction), 1e-4);
        assertEquals(0f, ScarEffectHandler.allowedHealthReduction(10f, 0.3f), 1e-6);
        assertEquals(0f, ScarEffectHandler.allowedHealthReduction(6f, 0.3f), 1e-6);
    }

    @Test
    void nonsenseReducesNothing() {
        assertEquals(0f, ScarEffectHandler.allowedHealthReduction(20f, Float.NaN), 1e-6);
        assertEquals(0f, ScarEffectHandler.allowedHealthReduction(20f, -1f), 1e-6);
        assertEquals(0f, ScarEffectHandler.allowedHealthReduction(Float.NaN, 0.3f), 1e-6);
    }
}
