package com.otectus.runic_gods.item.ability.impl;

import org.junit.jupiter.api.Test;

import java.util.EnumSet;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The Entropy Blade's sequence: seeded per player, never the same outcome twice running, every outcome reachable. */
class EntropyRotationTest {

    @Test
    void theSequenceIsSeededAndNeverRepeatsAnOutcomeTwiceRunning() {
        UUID player = UUID.fromString("0f1e2d3c-4b5a-6978-8796-a5b4c3d2e1f0");
        EntropyRotationAbility.Outcome last = null;
        EnumSet<EntropyRotationAbility.Outcome> seen = EnumSet.noneOf(EntropyRotationAbility.Outcome.class);
        for (int draw = 0; draw < 200; draw++) {
            EntropyRotationAbility.Outcome next = EntropyRotationAbility.draw(player, draw, last);
            assertNotEquals(last, next, "outcome repeated at draw " + draw);
            assertEquals(next, EntropyRotationAbility.draw(player, draw, last), "the same draw rerolled");
            seen.add(next);
            last = next;
        }
        assertTrue(seen.containsAll(EnumSet.allOf(EntropyRotationAbility.Outcome.class)), "some outcomes never appear: " + seen);
    }
}
