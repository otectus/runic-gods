package com.otectus.runic_gods.worship;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.capability.ClockState;
import com.otectus.runic_gods.capability.PlayerDivinityData;
import com.otectus.runic_gods.config.MaintenanceClock;
import com.otectus.runic_gods.data.CompiledGod;
import com.otectus.runic_gods.data.GodDefinition;
import com.otectus.runic_gods.data.RunicGodsDataManager;
import com.otectus.runic_gods.monument.RitualDeclaration;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

/**
 * Every faith deadline in one place, on the clock the player's profile uses.
 *
 * The online clock advances only while the player plays (see
 * {@link ClockState}); the real-time clock is wall-clock milliseconds. A
 * command, a refusal message and the status screen all ask here, so they never
 * disagree about a number, and a profile switch converts a player's remaining
 * time instead of reinterpreting the stored value: the remaining duration
 * carries over, capped at the new profile's full length for that deadline.
 */
public final class FaithClock {

    /** Twenty-four hours of online play, the unit decay_per_day is charged in on the online clock. */
    public static final long ONLINE_DAY_TICKS = 24L * 3600L * 20L;

    private FaithClock() {
    }

    // --- Sampling -----------------------------------------------------------

    /** Brings the player's online clock up to the current server tick. */
    public static void sample(ServerPlayer player, PlayerDivinityData data, boolean prayerActive,
                              boolean pauseWhilePraying) {
        long serverTick = player.serverLevel().getServer().overworld().getGameTime();
        data.getClock().sample(serverTick, prayerActive && pauseWhilePraying);
    }

    // --- Grace --------------------------------------------------------------

    /** Online ticks of grace one offering (or maintaining act) buys under the online clock. */
    public static long adventurerGraceTicks(@Nullable GodDefinition god) {
        if (god == null) {
            return CompiledGod.DEFAULT_ADVENTURER_GRACE_TICKS;
        }
        CompiledGod compiled = RunicGodsDataManager.getCompiled(god.id());
        return compiled != null ? compiled.adventurerGraceTicks() : CompiledGod.DEFAULT_ADVENTURER_GRACE_TICKS;
    }

    /** Wall-clock milliseconds of grace under the real-time clock. */
    public static long classicGraceMs(@Nullable GodDefinition god) {
        return god == null ? 0L : god.worship().offering().graceHours() * 3_600_000L;
    }

    /** Milliseconds left in the grace window on the player's own clock. */
    public static long graceRemainingMs(PlayerDivinityData data, @Nullable GodDefinition god, long nowMs) {
        if (god == null) {
            return 0L;
        }
        if (data.getClock().mode() == MaintenanceClock.ONLINE) {
            return data.getClock().graceRemaining() * 50L;
        }
        return Math.max(0L, classicGraceMs(god) - (nowMs - data.getLastOfferingEpochMs()));
    }

    /** Renews the grace window on both clocks, so a later profile switch has both to convert. */
    public static void renewGrace(PlayerDivinityData data, @Nullable GodDefinition god, long nowMs) {
        data.setLastOfferingEpochMs(nowMs);
        data.getClock().renewGrace(adventurerGraceTicks(god));
    }

    // --- Faith cooldown and curse ---------------------------------------------

    /** Milliseconds until this player may bind again after a departure; zero when free. */
    public static long faithCooldownRemainingMs(ServerPlayer player, PlayerDivinityData data) {
        return data.faithCooldownRemainingMs(System.currentTimeMillis());
    }

    /** Starts the faith-change cooldown on the player's clock, at the policy's length. */
    public static void startFaithCooldown(PlayerDivinityData data, FaithPolicy policy, long nowMs) {
        if (data.getClock().mode() == MaintenanceClock.ONLINE) {
            data.getClock().setFaithCooldownEnd(data.getClock().onlineTicks() + policy.faithCooldownTicks());
            data.setApostasyCooldownEndMs(0L);
        } else {
            data.setApostasyCooldownEndMs(nowMs + policy.faithCooldownMs());
            data.getClock().setFaithCooldownEnd(0L);
        }
    }

    /**
     * Starts a latent curse. Online: the policy's override length when it has
     * one, else the god's hours as play time. Real time: the god's hours.
     */
    public static void startCurse(PlayerDivinityData data, FaithPolicy policy, long godDurationMs, long nowMs) {
        if (data.getClock().mode() == MaintenanceClock.ONLINE) {
            long ticks = policy.curseOverrideTicks() > 0L ? policy.curseOverrideTicks() : godDurationMs / 50L;
            data.getClock().setCurseEnd(data.getClock().onlineTicks() + Math.max(1L, ticks));
            data.setLatentCurseEndMs(0L);
        } else {
            data.setLatentCurseEndMs(nowMs + Math.max(1L, godDurationMs));
            data.getClock().setCurseEnd(0L);
        }
    }

    // --- Prayer and rituals ---------------------------------------------------

    /** Seconds until the next prayer is allowed, measured in online play on every profile. */
    public static long prayerCooldownRemainingSeconds(PlayerDivinityData data, @Nullable GodDefinition god) {
        if (god == null || data.getClock().lastPrayer() < 0L) {
            return 0L;
        }
        long cooldownTicks = god.worship().prayer().cooldownSeconds() * 20L;
        long elapsed = data.getClock().onlineTicks() - data.getClock().lastPrayer();
        long remaining = cooldownTicks - Math.max(0L, elapsed);
        return remaining <= 0L ? 0L : (remaining + 19L) / 20L;
    }

    /** The cooldown a ritual starts for this player under the world's profile, in ticks. */
    public static long ritualCooldownTicks(ServerPlayer player, RitualDeclaration ritual) {
        return ritualCooldownTicks(ritual);
    }

    /** The cooldown a ritual starts under the world's profile and multiplier, in ticks; the same for everyone. */
    public static long ritualCooldownTicks(RitualDeclaration ritual) {
        double multiplier = 1.0;
        try {
            multiplier = com.otectus.runic_gods.config.RunicGodsConfig.SERVER.ritualCooldownMultiplier.get();
        } catch (RuntimeException e) {
            multiplier = 1.0;
        }
        long base = FaithPolicy.current().classicRituals() ? ritual.classicCooldownTicks() : ritual.adventurerCooldownTicks();
        return Math.max(0L, Math.round(base * multiplier));
    }

    // --- Profile switches -------------------------------------------------------

    /**
     * Moves a player's live deadlines onto the policy's clock. Runs once per
     * switch: the new mode is recorded, so the next settlement finds nothing to do.
     *
     * @return true when a conversion happened
     */
    public static boolean convertIfNeeded(PlayerDivinityData data, @Nullable GodDefinition god, FaithPolicy policy,
                                          long nowMs) {
        ClockState clock = data.getClock();
        if (clock.mode() == policy.clock()) {
            return false;
        }
        long online = clock.onlineTicks();
        if (policy.clock() == MaintenanceClock.ONLINE) {
            long graceTicks = adventurerGraceTicks(god);
            long remainingGraceTicks = Math.min(graceTicks, Math.max(0L,
                    classicGraceMs(god) - (nowMs - data.getLastOfferingEpochMs())) / 50L);
            clock.setGraceEnd(online + remainingGraceTicks);
            long faithMs = Math.max(0L, data.getApostasyCooldownEndMs() - nowMs);
            clock.setFaithCooldownEnd(faithMs > 0L ? online + Math.min(policy.faithCooldownTicks(), faithMs / 50L) : 0L);
            long curseMs = Math.max(0L, data.getLatentCurseEndMs() - nowMs);
            if (curseMs > 0L) {
                long cap = policy.curseOverrideTicks() > 0L ? policy.curseOverrideTicks() : curseMs / 50L;
                clock.setCurseEnd(online + Math.max(1L, Math.min(cap, curseMs / 50L)));
                data.setLatentCurseEndMs(0L);
            } else {
                // An expired curse keeps its past real-time deadline so its expiry still runs once.
                clock.setCurseEnd(0L);
            }
            clock.setSettledOnline(online);
            data.setApostasyCooldownEndMs(0L);
        } else {
            long classicMs = classicGraceMs(god);
            long remainingGraceMs = Math.min(classicMs, clock.graceRemaining() * 50L);
            data.setLastOfferingEpochMs(nowMs - (classicMs - remainingGraceMs));
            long faithTicks = Math.max(0L, clock.faithCooldownEnd() - online);
            data.setApostasyCooldownEndMs(faithTicks > 0L ? nowMs + Math.min(policy.faithCooldownMs(), faithTicks * 50L) : 0L);
            if (clock.curseEnd() > 0L) {
                long curseTicks = Math.max(0L, clock.curseEnd() - online);
                data.setLatentCurseEndMs(curseTicks > 0L ? nowMs + curseTicks * 50L : Math.max(1L, nowMs - 1L));
            }
            data.advanceSettlement(nowMs);
            clock.setFaithCooldownEnd(0L);
            clock.setCurseEnd(0L);
        }
        // The offering ledger keeps its counts; only its time base changes.
        data.getOfferingLedger().rebase(policy.clock() == MaintenanceClock.ONLINE ? online : nowMs);
        RunicGodsMod.LOGGER.info("Converted divinity deadlines from {} to {} under the {} profile",
                clock.mode(), policy.clock(), policy.profile());
        clock.setMode(policy.clock());
        return true;
    }

    // --- Display ---------------------------------------------------------------

    /** A duration as the largest two units, e.g. "2h 5m", never "0h". */
    public static Component describe(long ms) {
        long totalSeconds = Math.max(0L, (ms + 999L) / 1000L);
        long days = totalSeconds / 86_400L;
        long hours = (totalSeconds % 86_400L) / 3_600L;
        long minutes = (totalSeconds % 3_600L) / 60L;
        long seconds = totalSeconds % 60L;
        if (days > 0) {
            return Component.translatable("runic_gods.time.days_hours", days, hours);
        }
        if (hours > 0) {
            return Component.translatable("runic_gods.time.hours_minutes", hours, minutes);
        }
        if (minutes > 0) {
            return Component.translatable("runic_gods.time.minutes_seconds", minutes, seconds);
        }
        return Component.translatable("runic_gods.time.seconds", seconds);
    }

    /** Ticks rendered through {@link #describe(long)}. */
    public static Component describeTicks(long ticks) {
        return describe(Math.max(0L, ticks) * 50L);
    }

    /** "of play" or "real time", appended where a deadline is shown. */
    public static Component clockLabel(PlayerDivinityData data) {
        return Component.translatable(data.getClock().mode() == MaintenanceClock.ONLINE
                ? "runic_gods.time.clock.online" : "runic_gods.time.clock.real_time");
    }
}
