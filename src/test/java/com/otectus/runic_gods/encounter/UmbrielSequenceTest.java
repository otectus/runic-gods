package com.otectus.runic_gods.encounter;

import com.otectus.runic_gods.boss.ability.profile.ChaosSequencer;
import net.minecraft.util.RandomSource;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Guards the one promise Umbriel's randomness makes: only the order moves. Every
 * component, its telegraph and its damage key are fixed, phase one never sees the
 * final phase's extra piece, and no sequence ever repeats a component.
 */
class UmbrielSequenceTest {

    private static final int DRAWS = 500;

    @Test
    void everyDrawIsAPermutationPrefixOfItsPhasePool() {
        RandomSource random = RandomSource.create(20240903L);

        for (int phase = 0; phase <= 1; phase++) {
            List<String> pool = ChaosSequencer.pool(phase);
            for (int draw = 0; draw < DRAWS; draw++) {
                List<String> sequence = ChaosSequencer.nextSequence(random, phase);

                assertEquals(ChaosSequencer.SEQUENCE_LENGTH, sequence.size(),
                        "phase " + phase + " drew " + sequence);
                assertEquals(sequence.size(), new HashSet<>(sequence).size(),
                        "a component came up twice in " + sequence);
                assertTrue(pool.containsAll(sequence),
                        "phase " + phase + " drew something outside its pool: " + sequence);
            }
        }
    }

    @Test
    void phaseOneNeverDrawsTheFinalPhasePiece() {
        RandomSource random = RandomSource.create(77L);
        for (int draw = 0; draw < DRAWS; draw++) {
            assertFalse(ChaosSequencer.nextSequence(random, 0).contains("entropy_burst"),
                    "phase one drew the final phase's component");
        }
    }

    @Test
    void theOrderIsTheOnlyThingThatMoves() {
        Map<String, ChaosSequencer.ComponentStats> before = Map.copyOf(ChaosSequencer.STATS);

        RandomSource random = RandomSource.create(4242L);
        Set<List<String>> orderings = new LinkedHashSet<>();
        for (int draw = 0; draw < DRAWS; draw++) {
            orderings.add(ChaosSequencer.nextSequence(random, 1));
        }

        assertTrue(orderings.size() > 1, "every draw came back in the same order");
        assertEquals(before, ChaosSequencer.STATS, "the component stat table moved");
    }
}
