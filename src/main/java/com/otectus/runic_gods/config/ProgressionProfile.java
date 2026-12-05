package com.otectus.runic_gods.config;

/**
 * The balance profile a world runs. A profile is a named bundle of the clock,
 * decay and penalty policy below; it never hides behaviour beyond what
 * {@code /runic_gods admin config effective} prints.
 *
 * <p>The constant names are written into the server TOML, so they must not be
 * renamed.
 */
public enum ProgressionProfile {
    /** Adventurer on a new world, Classic on a world upgraded from 0.2.x. */
    AUTO,
    /** Online-play clocks, no offline decay, short and recoverable departures. */
    ADVENTURER,
    /** The 0.2.x policy: real-time grace, offline decay, long faith cooldowns. */
    CLASSIC,
    /** Every value read individually from {@code progression.custom}. */
    CUSTOM
}
