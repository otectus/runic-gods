package com.otectus.runic_gods.compat;

/**
 * Outcome of an attempt to replace a BrassAmber Battletower golem with a god
 * boss. Only {@link #SPAWNED} means the boss actually joined the level and the
 * world state was committed — every other value must leave the golem alone.
 */
public enum BossSpawnResult {
    /** A boss entity was added and the tower assignment was persisted. */
    SPAWNED,
    /** The rolled god already owns another tower. */
    GOD_ALREADY_ASSIGNED,
    /** No god definition is loaded for the rolled id. */
    UNKNOWN_GOD,
    /** Every god is already assigned, or the mapper produced nothing. */
    NO_ELIGIBLE_GOD,
    /** {@code Level.addFreshEntity} refused the boss; nothing was persisted. */
    ENTITY_ADD_FAILED,
    /** Boss spawning is switched off in the config. */
    DISABLED
}
