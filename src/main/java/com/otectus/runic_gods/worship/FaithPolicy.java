package com.otectus.runic_gods.worship;

import com.otectus.runic_gods.config.MaintenanceClock;
import com.otectus.runic_gods.config.ProgressionProfile;
import com.otectus.runic_gods.config.RunicGodsConfig;
import com.otectus.runic_gods.worldstate.GodWorldState;
import net.minecraft.server.MinecraftServer;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

/**
 * The effective progression policy of the running world, expanded from the
 * configured profile into every value it decides. Nothing reads the profile
 * name to infer behaviour: callers read these fields, and
 * {@code /runic_gods admin config effective} prints them, so a profile can never hide
 * a rule.
 *
 * @param profile                 the resolved profile (AUTO is never returned)
 * @param clock                   what maintenance deadlines are measured in
 * @param offlineDecay            whether favor decays for time spent offline
 * @param prayerMaintains         whether a completed prayer renews the grace window
 * @param faithCooldownTicks      ONLINE clock: online ticks between a departure and a new binding
 * @param faithCooldownMs         REAL_TIME clock: the same in wall-clock milliseconds
 * @param curseOverrideTicks      ONLINE clock: curse length in online ticks; 0 uses the god's own
 * @param classicRituals          use classic (daily/weekly) ritual cooldowns
 * @param classicDepartures       full curse severity and the 0.2 pursuer finale ({@code legacy})
 * @param favorGainMultiplier     applied to favor from prayer, offering and devotion
 * @param offlineCapMs            the most offline time one settlement charges (REAL_TIME)
 * @param pauseWhilePraying       an active prayer pauses decay and the grace clock
 */
public record FaithPolicy(
        ProgressionProfile profile,
        MaintenanceClock clock,
        boolean offlineDecay,
        boolean prayerMaintains,
        long faithCooldownTicks,
        long faithCooldownMs,
        long curseOverrideTicks,
        boolean classicRituals,
        boolean classicDepartures,
        double favorGainMultiplier,
        long offlineCapMs,
        boolean pauseWhilePraying
) {
    private static final long MINUTE_TICKS = 20L * 60L;

    /** The default for a new world: forgiving, play-session-scale clocks. */
    public static FaithPolicy adventurer(double favorGainMultiplier, boolean pauseWhilePraying) {
        return new FaithPolicy(ProgressionProfile.ADVENTURER, MaintenanceClock.ONLINE, false, true,
                30L * MINUTE_TICKS, 30L * 60_000L, 20L * MINUTE_TICKS, false, false,
                favorGainMultiplier, 0L, pauseWhilePraying);
    }

    /** The 0.2 policy, from the existing common keys. */
    public static FaithPolicy classic(double favorGainMultiplier, long apostasyCooldownDays, long offlineCapHours,
                                      boolean pauseWhilePraying) {
        long cooldownMs = Math.max(0L, apostasyCooldownDays) * 86_400_000L;
        return new FaithPolicy(ProgressionProfile.CLASSIC, MaintenanceClock.REAL_TIME, true, false,
                cooldownMs / 50L, cooldownMs, 0L, true, true,
                favorGainMultiplier, Math.max(0L, offlineCapHours) * 3_600_000L, pauseWhilePraying);
    }

    /** A policy a GameTest pins so its outcome does not depend on the world it happens to run in. */
    @org.jetbrains.annotations.Nullable
    private static volatile FaithPolicy pinned;

    /**
     * Test seam: every {@link #current()} returns {@code policy} until
     * {@link #unpin()}. The GameTest world is reused between runs, so whether
     * AUTO resolves to Classic there depends on its history, not on the test.
     */
    public static void pin(FaithPolicy policy) {
        pinned = policy;
    }

    public static void unpin() {
        pinned = null;
    }

    /** The policy of the running server, or Adventurer defaults when there is none (tests, datagen). */
    public static FaithPolicy current() {
        FaithPolicy fixed = pinned;
        if (fixed != null) {
            return fixed;
        }
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        boolean legacy = false;
        if (server != null) {
            try {
                legacy = GodWorldState.get(server).isLegacyWorld();
            } catch (RuntimeException e) {
                legacy = false;
            }
        }
        return resolve(legacy);
    }

    /** Resolves the configured profile; AUTO picks Classic only for a world upgraded from 0.2.x. */
    public static FaithPolicy resolve(boolean legacyWorld) {
        ProgressionProfile configured;
        double gain;
        boolean pause;
        long cooldownDays;
        long capHours;
        try {
            configured = RunicGodsConfig.SERVER.progressionProfile.get();
            gain = RunicGodsConfig.SERVER.favorGainMultiplier.get();
        } catch (RuntimeException e) {
            configured = ProgressionProfile.AUTO;
            gain = 1.0;
        }
        try {
            pause = RunicGodsConfig.COMMON.favorDecayPausedWhilePraying.get();
            cooldownDays = RunicGodsConfig.COMMON.apostasyCooldownDays.get();
            capHours = RunicGodsConfig.COMMON.favorOfflineCatchUpHours.get();
        } catch (RuntimeException e) {
            pause = true;
            cooldownDays = 21L;
            capHours = 72L;
        }
        ProgressionProfile profile = configured == ProgressionProfile.AUTO
                ? (legacyWorld ? ProgressionProfile.CLASSIC : ProgressionProfile.ADVENTURER)
                : configured;
        return switch (profile) {
            case CLASSIC -> classic(gain, cooldownDays, capHours, pause);
            case CUSTOM -> custom(gain, pause, capHours);
            default -> adventurer(gain, pause);
        };
    }

    private static FaithPolicy custom(double gain, boolean pause, long capHours) {
        var server = RunicGodsConfig.SERVER;
        MaintenanceClock clock = server.customMaintenanceClock.get();
        long cooldownTicks = server.customFaithCooldownMinutes.get() * MINUTE_TICKS;
        return new FaithPolicy(ProgressionProfile.CUSTOM, clock, server.customOfflineDecay.get(),
                server.customPrayerMaintains.get(), cooldownTicks, cooldownTicks * 50L,
                server.customCurseMinutes.get() * MINUTE_TICKS, server.customClassicRitualCooldowns.get(),
                server.customClassicDepartures.get(), gain, Math.max(0L, capHours) * 3_600_000L, pause);
    }
}
