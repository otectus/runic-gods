package com.otectus.runic_gods.boss.encounter;

/** The behaviour each boss goal represents, so the controller can gate it by state. */
public enum GoalKind {
    MELEE,
    LEAP,
    SHIELD,
    STRAFE,
    REPOSITION,
    RANGED,
    SPELL,
    WANDER,
    RETURN
}
