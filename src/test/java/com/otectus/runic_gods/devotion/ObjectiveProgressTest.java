package com.otectus.runic_gods.devotion;

import com.google.gson.JsonObject;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The accounting every objective shares, with the negative cases the brief
 * asks for: repeats of one kind, a farmed key, a completion straight after a
 * completion, and splitting work into many small acts all earn nothing extra.
 */
class ObjectiveProgressTest {

    private static final long MINUTE = 1200L;

    private static ObjectiveSpec spec(ObjectiveType type, int goal, long cooldown, long window, int limit) {
        return new ObjectiveSpec(ResourceLocation.fromNamespaceAndPath("runic_gods", "test"), "objective", type, "test", 1.5f, goal,
                cooldown, window, limit, 0L, new JsonObject(), null, null, null, null);
    }

    @Test
    void aDistinctObjectiveCountsEachKindOncePerWindow() {
        ObjectiveSpec spec = spec(ObjectiveType.CRAFT_CATEGORY, 2, 15 * MINUTE, 180 * MINUTE, 6);
        ObjectiveProgress progress = new ObjectiveProgress();
        assertEquals(ObjectiveProgress.Offer.COUNTED, progress.offer("#minecraft:swords", 1, true, 0, 0L, spec));
        assertEquals(ObjectiveProgress.Offer.DUPLICATE, progress.offer("#minecraft:swords", 1, true, 0, 10L, spec),
                "crafting a second sword counted as a new kind");
        assertEquals(1, progress.progress());
        progress.offer("#minecraft:axes", 1, true, 0, 20L, spec);
        assertTrue(progress.reached(spec));

        progress.markCompleted(20L, spec);
        // The same kinds cannot complete it again inside the window, even after the cooldown.
        assertEquals(ObjectiveProgress.Offer.DUPLICATE, progress.offer("#minecraft:swords", 1, true, 0, 20 * MINUTE, spec));
        // A new window forgets them.
        assertEquals(ObjectiveProgress.Offer.COUNTED, progress.offer("#minecraft:swords", 1, true, 0, 200 * MINUTE, spec));
    }

    @Test
    void aPerKindCapStopsFarmingOneCreature() {
        ObjectiveSpec spec = spec(ObjectiveType.DISTINCT_KILLS, 8, 15 * MINUTE, 120 * MINUTE, 6);
        ObjectiveProgress progress = new ObjectiveProgress();
        for (int i = 0; i < 3; i++) {
            assertEquals(ObjectiveProgress.Offer.COUNTED, progress.offer("minecraft:zombie", 1, false, 3, i, spec));
        }
        assertEquals(ObjectiveProgress.Offer.CAPPED, progress.offer("minecraft:zombie", 1, false, 3, 4L, spec),
                "a fourth zombie counted towards laying varied undead to rest");
        assertEquals(3, progress.progress());
    }

    @Test
    void aCompletionStartsTheCooldownAndThePeriodLimitHolds() {
        ObjectiveSpec spec = spec(ObjectiveType.REPAIR, 1, 20 * MINUTE, 120 * MINUTE, 2);
        ObjectiveProgress progress = new ObjectiveProgress();
        progress.offer("minecraft:iron_pickaxe", 1, false, 0, 0L, spec);
        progress.markCompleted(0L, spec);
        assertEquals(ObjectiveProgress.Offer.COOLDOWN, progress.offer("minecraft:iron_axe", 1, false, 0, MINUTE, spec));

        progress.offer("minecraft:iron_axe", 1, false, 0, 21 * MINUTE, spec);
        progress.markCompleted(21 * MINUTE, spec);
        assertEquals(ObjectiveProgress.Offer.LIMITED, progress.offer("minecraft:shears", 1, false, 0, 45 * MINUTE, spec),
                "the objective completed more often than its repeat limit");
        // Four hours of play later the period has passed.
        assertEquals(ObjectiveProgress.Offer.COUNTED, progress.offer("minecraft:shears", 1, false, 0,
                ObjectiveProgress.REPEAT_PERIOD_TICKS + MINUTE, spec));
        assertEquals(2, progress.completions());
    }

    @Test
    void healingAccruesWholePointsAndCapsEachTarget() {
        ObjectiveSpec spec = spec(ObjectiveType.HEAL_ALLIES, 20, 20 * MINUTE, 120 * MINUTE, 6);
        ObjectiveProgress progress = new ObjectiveProgress();
        progress.offerPartial("ally", 0.5, 10, 0L, spec);
        assertEquals(0, progress.progress());
        progress.offerPartial("ally", 0.75, 10, 1L, spec);
        assertEquals(1, progress.progress(), "fractional healing was lost");
        for (int i = 0; i < 30; i++) {
            progress.offerPartial("ally", 1.0, 10, 2L + i, spec);
        }
        assertEquals(10, progress.progress(), "one ally healed past the per-target cap");
    }

    @Test
    void stateRoundTripsAndStaysBounded() {
        ObjectiveSpec spec = spec(ObjectiveType.PLANT_HABITAT, 8, 0L, 120 * MINUTE, 6);
        ObjectiveProgress progress = new ObjectiveProgress();
        for (int i = 0; i < ObjectiveProgress.MAX_KEYS + 10; i++) {
            progress.offer("pos:" + i, 1, true, 0, i, spec);
            progress.addKind("kind:" + i);
        }
        assertEquals(ObjectiveProgress.MAX_KEYS, progress.seen().size());
        assertEquals(ObjectiveProgress.MAX_KEYS, progress.kinds().size());
        progress.scratch().putLong("LastStrike", 42L);

        ObjectiveProgress loaded = ObjectiveProgress.load(progress.save());
        assertEquals(progress.progress(), loaded.progress());
        assertEquals(progress.seen(), loaded.seen());
        assertEquals(42L, loaded.scratch().getLong("LastStrike"));
        assertFalse(loaded.seen().contains("pos:0"), "the oldest key survived past the bound");
    }
}
