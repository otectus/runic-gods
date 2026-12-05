package com.otectus.runic_gods.monument;

import com.google.gson.JsonObject;
import com.otectus.runic_gods.capability.DivineTier;

/**
 * One tier's monument ritual as the god definition declares it, compiled at
 * reload: the handler type, both profiles' cooldowns in ticks, and the raw
 * parameters the handler reads.
 *
 * @param classicCooldownTicks   the authored cooldown (the 0.2 numbers, in server ticks)
 * @param adventurerCooldownTicks the play-session cooldown the Adventurer profile uses
 */
public record RitualDeclaration(DivineTier tier, String type, long classicCooldownTicks,
                                long adventurerCooldownTicks, JsonObject parameters) {

    /** Adventurer's default when a pack declares no {@code adventurer_cooldown}. */
    public static long defaultAdventurerTicks(long classicTicks) {
        long tenMinutes = 20L * 600L;
        return Math.min(classicTicks, Math.max(tenMinutes, classicTicks / 48L));
    }
}
