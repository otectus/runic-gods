package com.otectus.runic_gods.config;

/**
 * Which time base a player's maintenance deadlines are measured in. Stored on
 * the player next to the deadlines themselves, so switching the profile
 * converts a deadline instead of silently reinterpreting it.
 */
public enum MaintenanceClock {
    /** Ticks the player has spent online; stops while they are away. */
    ONLINE,
    /** Wall-clock milliseconds; keeps running while the server is down. */
    REAL_TIME
}
