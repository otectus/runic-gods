package com.otectus.runic_gods.worship;

/**
 * Why a worship transaction was submitted. The cause selects which events the
 * service posts at commit and appears in every rejection log, so a bad mutation
 * can be traced back to the system that asked for it.
 */
public enum WorshipCause {
    BINDING,
    PRAYER,
    OFFERING,
    DEVOTION,
    /** A published wager stake taken or returned; never multiplied. */
    WAGER,
    RITUAL,
    DECAY_SETTLE,
    GRACE_EXPIRY,
    APOSTASY_START,
    APOSTASY_SUCCESS,
    APOSTASY_FAILURE,
    CURSE_EXPIRY,
    DEATH_CLONE,
    ADMIN_COMMAND,
    PUBLIC_API,
    RELOAD,
    LOGIN,
    RESPAWN,
    FAITH_RELEASE,
    RECONCILIATION,
    /** A player gave up a departure trial before its finale. */
    TRIAL_CANCEL,
    /** A rival contest won or a reconciliation prayed. */
    RIVALRY
}
