package com.otectus.runic_gods.client;

import com.otectus.runic_gods.config.RunicGodsConfig;

/**
 * Client-side particle budget. Every purely cosmetic emitter routes its counts
 * through {@link #scale(int)} so a player on a weak machine can turn the noise
 * down without losing anything they need to react to.
 *
 * <p>Deliberately free of {@code net.minecraft.client} references so the config
 * class, which is common, can name {@link Tier}.
 */
public final class ParticleBudget {

    public enum Tier {
        FULL,
        REDUCED,
        MINIMAL
    }

    private static final int REDUCED_PERCENT = 45;

    private ParticleBudget() {
    }

    public static Tier tier() {
        return RunicGodsConfig.CLIENT.particleTier.get();
    }

    /** False on MINIMAL, where cosmetic emitters skip their work entirely. */
    public static boolean allowCosmetic() {
        return tier() != Tier.MINIMAL;
    }

    /**
     * Scales a cosmetic particle count: FULL keeps it, REDUCED drops it to about
     * 45% (never below one, so small bursts stay legible), MINIMAL returns 0.
     */
    public static int scale(int count) {
        if (count <= 0) {
            return 0;
        }
        return switch (tier()) {
            case FULL -> count;
            case REDUCED -> Math.max(1, (count * REDUCED_PERCENT) / 100);
            case MINIMAL -> 0;
        };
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
