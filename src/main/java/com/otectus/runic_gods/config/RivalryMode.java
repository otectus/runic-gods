package com.otectus.runic_gods.config;

/** How the pantheon's rivalries show up in play. */
public enum RivalryMode {
    /**
     * CONTESTS, under every profile. The 0.2 scheduler counted who was online
     * and debuffed the smaller faith, so even an upgraded world only runs it
     * when an operator asks for LEGACY.
     */
    AUTO,
    /** Rivalries are lore only; nothing runs in the background. */
    OFF,
    /** Voluntary rival contests and reconciliation; event-driven, no scheduler. */
    CONTESTS,
    /** The 0.2.x follower-count pressure scheduler and its debuffs. Opt-in. */
    LEGACY
}
