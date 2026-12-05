package com.otectus.runic_gods.monument;

import com.otectus.runic_gods.capability.PlayerDivinityData;

/**
 * The monument ability cooldown ledger, keyed by player, god and ability.
 *
 * 0.2.0 kept the last-use stamp on the monument block entity, so breaking the
 * monument and placing a fresh one handed back a zeroed cooldown. The player's
 * capability owns it instead: a cooldown is a property of who used the ability
 * and which ability it was, never of the block it was used on.
 *
 * Ticks, not wall-clock milliseconds. A monument cooldown must not accrue while
 * the server is down, which is the split {@code GameClock} documents.
 */
public final class MonumentCooldowns {

    private MonumentCooldowns() {
    }

    /** {@code god_id|ability_type} - stable across a break-and-replace cycle. */
    public static String key(String godId, String abilityType) {
        return godId + "|" + abilityType;
    }

    public static boolean isOnCooldown(PlayerDivinityData data, String godId, String abilityType, long nowTick) {
        return remainingTicks(data, godId, abilityType, nowTick) > 0L;
    }

    public static long remainingTicks(PlayerDivinityData data, String godId, String abilityType, long nowTick) {
        long endTick = data.getMonumentCooldownEndTick(key(godId, abilityType));
        return Math.max(0L, endTick - nowTick);
    }

    /** Rounds up, so a cooldown with a tick left never reports as ready. */
    public static long remainingSeconds(PlayerDivinityData data, String godId, String abilityType, long nowTick) {
        return (remainingTicks(data, godId, abilityType, nowTick) + 19L) / 20L;
    }

    /** Starts the cooldown from now. A non-positive duration clears it instead. */
    public static void start(PlayerDivinityData data, String godId, String abilityType,
                             long cooldownSeconds, long nowTick) {
        String key = key(godId, abilityType);
        if (cooldownSeconds <= 0L) {
            data.getMonumentCooldownEndTicks().remove(key);
            return;
        }
        data.setMonumentCooldownEndTick(key, nowTick + cooldownSeconds * 20L);
    }

    /** Starts the cooldown from now, in ticks. A non-positive duration clears it instead. */
    public static void startTicks(PlayerDivinityData data, String godId, String abilityType,
                                  long cooldownTicks, long nowTick) {
        String key = key(godId, abilityType);
        if (cooldownTicks <= 0L) {
            data.getMonumentCooldownEndTicks().remove(key);
            return;
        }
        data.setMonumentCooldownEndTick(key, nowTick + cooldownTicks);
    }

    /**
     * Drops entries that have already elapsed. Called whenever one is written so
     * a long-lived save does not accumulate a key per ability it ever used.
     */
    public static void pruneExpired(PlayerDivinityData data, long nowTick) {
        data.getMonumentCooldownEndTicks().entrySet().removeIf(entry -> entry.getValue() <= nowTick);
    }
}
