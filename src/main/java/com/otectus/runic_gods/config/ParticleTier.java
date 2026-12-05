package com.otectus.runic_gods.config;

/**
 * How much purely cosmetic particle work the client should do.
 *
 * <p>Lives in the common config package rather than beside the client-side
 * {@code ParticleBudget} that consumes it, so the config spec can name the type
 * without common code importing the client package. The constant names are
 * written into the TOML by {@code defineEnum}, so they must not be renamed.
 */
public enum ParticleTier {
    FULL,
    REDUCED,
    MINIMAL
}
