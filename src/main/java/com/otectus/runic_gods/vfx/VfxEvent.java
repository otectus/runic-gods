package com.otectus.runic_gods.vfx;

/** Stable semantic events; gameplay is never executed by a visual handler. */
public enum VfxEvent {
    MANIFEST, IDLE, AGGRO, TELEGRAPH, ATTACK, IMPACT, HAZARD, SHIELD, SUMMON,
    PHASE, ENRAGE, HURT, DEFEAT, CLEANUP, WEAPON, MONUMENT, PRAYER, OFFERING,
    BINDING, TIER_UP, RIVAL_PRESSURE, APOSTASY, CURSE_LIFTED, INTERRUPT;

    public boolean essential() { return this == TELEGRAPH || this == HAZARD; }

    /** State changes clear a tell even when the replacement's decoration is disabled. */
    public boolean endsTelegraph() {
        return this == ATTACK || this == INTERRUPT || this == PHASE || this == ENRAGE;
    }
}
