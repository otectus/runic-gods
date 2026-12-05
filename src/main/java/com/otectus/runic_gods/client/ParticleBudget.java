package com.otectus.runic_gods.client;

import com.otectus.runic_gods.config.ParticleTier;
import com.otectus.runic_gods.config.RunicGodsConfig;
import com.otectus.runic_gods.vfx.VfxBudget;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;

/**
 * Client-side particle budget. Every purely cosmetic emitter routes its counts
 * through {@link #scale(int)} or {@link #admit(long, int)} so a player on a weak
 * machine can turn the noise down without losing anything they need to react to.
 *
 * One per-tick budget is shared by every cosmetic emitter the mod owns: the
 * semantic VFX engine, legacy particle sprites (effect clouds), ritual and
 * departure bursts, ritual aura rings, idol smoke and the monument halo. It
 * caps them together at {@code maxParticlesPerTick}, and each owner (an
 * encounter, a monument, an aura, or all legacy sprites together) at
 * {@code maxEncounterParticlesPerTick}.
 *
 * <p>The tier itself is {@link ParticleTier}, which lives in the common config
 * package so the config spec can name it without importing this package.
 */
public final class ParticleBudget {

    private static final int REDUCED_PERCENT = 45;
    /** One owner for every legacy sprite (effect-cloud motes and the like), so together they cannot exceed one owner's share. */
    public static final int LEGACY_OWNER = Integer.MIN_VALUE + 7;

    private static final VfxBudget SHARED = new VfxBudget();
    /** Carries the fractional remainder when single particles are thinned at REDUCED or Decreased. */
    private static int thinning;
    /** Read-only measurement counters for {@code /runic_vfx_stats}: single-particle admissions and the busiest tick. */
    private static long admitted, refused;
    private static int peakTick;

    private ParticleBudget() {
    }

    public static ParticleTier tier() {
        return RunicGodsConfig.CLIENT.particleTier.get();
    }

    /** False on MINIMAL, where cosmetic emitters skip their work entirely. */
    public static boolean allowCosmetic() {
        return tier() != ParticleTier.MINIMAL && Minecraft.getInstance().options.particles().get() != ParticleStatus.MINIMAL;
    }

    /**
     * Scales a cosmetic particle count: FULL keeps it, REDUCED drops it to about
     * 45% (never below one, so small bursts stay legible), MINIMAL returns 0.
     */
    public static int scale(int count) {
        if (count <= 0) {
            return 0;
        }
        int scaled = switch (tier()) {
            case FULL -> count;
            case REDUCED -> Math.max(1, (count * REDUCED_PERCENT) / 100);
            case MINIMAL -> 0;
        };
        return switch (Minecraft.getInstance().options.particles().get()) {
            case ALL -> scaled;
            case DECREASED -> scaled == 0 ? 0 : Math.max(1, scaled * REDUCED_PERCENT / 100);
            case MINIMAL -> 0;
        };
    }

    /** The share of cosmetic particles kept, 0-100, from the mod tier and Minecraft's own setting together. */
    public static int percent() {
        int tier = switch (tier()) {
            case FULL -> 100;
            case REDUCED -> REDUCED_PERCENT;
            case MINIMAL -> 0;
        };
        int minecraft = switch (Minecraft.getInstance().options.particles().get()) {
            case ALL -> 100;
            case DECREASED -> REDUCED_PERCENT;
            case MINIMAL -> 0;
        };
        return tier * minecraft / 100;
    }

    /**
     * Claims up to {@code requested} particles for {@code owner} this tick from the
     * shared budget; returns how many may be made.
     */
    public static int claim(long gameTime, int owner, int requested) {
        int granted = SHARED.claim(gameTime, owner, requested, RunicGodsConfig.CLIENT.maxParticlesPerTick.get(),
                RunicGodsConfig.CLIENT.maxEncounterParticlesPerTick.get());
        peakTick = Math.max(peakTick, SHARED.spent());
        return granted;
    }

    /**
     * Whether one more cosmetic particle may be made: the tier and Minecraft's
     * setting thin a stream of single particles to their share, and the shared
     * budget caps what remains.
     */
    public static boolean admit(long gameTime, int owner) {
        int percent = percent();
        if (percent <= 0) {
            refused++;
            return false;
        }
        if (percent < 100) {
            thinning += percent;
            if (thinning < 100) {
                refused++;
                return false;
            }
            thinning -= 100;
        }
        boolean granted = claim(gameTime, owner, 1) > 0;
        if (granted) admitted++; else refused++;
        return granted;
    }

    public static void clear() {
        SHARED.clear();
        thinning = 0;
        admitted = refused = 0;
        peakTick = 0;
    }

    /** {admitted single particles, refused single particles, most particles claimed in one tick}. */
    public static long[] counters() {
        return new long[]{admitted, refused, peakTick};
    }

    public static void resetCounters() {
        admitted = refused = 0;
        peakTick = 0;
    }

    /**
     * Pass-through for telegraph particles. Attack tells are gameplay, not
     * decoration, so they are never scaled — this exists to make that explicit
     * at the call site.
     */
    public static int telegraph(int count) {
        return count;
    }
}
