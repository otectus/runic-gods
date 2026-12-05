package com.otectus.runic_gods.boss.ability.profile;

import net.minecraft.util.RandomSource;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * Umbriel's sequence draw. The only thing chance touches is the order: every
 * component, its telegraph and its damage are fixed, so a party learns the five
 * pieces once and then only ever has to read which three came up and in what
 * order.
 */
public final class ChaosSequencer {

    /** The components Umbriel opens with. */
    public static final List<String> BASE_POOL =
            List.of("entropy_slash", "chaos_bolt", "blink_step", "upheaval");

    /** The final phase adds one piece and nothing else. */
    public static final List<String> PHASE2_POOL = List.of(
            "entropy_slash", "chaos_bolt", "blink_step", "upheaval", "entropy_burst");

    /** How many components a sequence holds. */
    public static final int SEQUENCE_LENGTH = 3;

    /**
     * One component's fixed shape.
     *
     * @param telegraphTicks how long the wind-up runs
     * @param damageMultKey  the encounter key its damage is read from
     * @param hitbox         what the component covers, for the design table
     */
    public record ComponentStats(int telegraphTicks, String damageMultKey, String hitbox) {
    }

    /** The constant stat table. Nothing in the fight ever rewrites an entry. */
    public static final Map<String, ComponentStats> STATS = Map.of(
            "entropy_slash", new ComponentStats(10, "slash_damage_mult", "3-block cone"),
            "chaos_bolt", new ComponentStats(12, "bolt_damage_mult", "hit-scan line"),
            "blink_step", new ComponentStats(8, "", "no hitbox"),
            "upheaval", new ComponentStats(18, "upheaval_damage_mult", "3-block ring"),
            "entropy_burst", new ComponentStats(20, "burst_damage_mult", "radial burst"));

    private ChaosSequencer() {
    }

    /** The pool the phase draws from. */
    public static List<String> pool(int phaseIndex) {
        return phaseIndex == 1 ? PHASE2_POOL : BASE_POOL;
    }

    /**
     * Three components, in a shuffled order. A prefix of a permutation of the
     * pool, so the same component never appears twice in one sequence.
     */
    public static List<String> nextSequence(RandomSource random, int phaseIndex) {
        List<String> drawn = new ArrayList<>(pool(phaseIndex));
        Collections.shuffle(drawn, new java.util.Random(random.nextLong()));
        return List.copyOf(drawn.subList(0, SEQUENCE_LENGTH));
    }
}
