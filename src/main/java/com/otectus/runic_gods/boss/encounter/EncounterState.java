package com.otectus.runic_gods.boss.encounter;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * The explicit encounter state machine that sits above the goal layer. The
 * controller only ever moves along an edge {@link #canTransition} allows, so a
 * misbehaving goal can never drop the boss into a state the presentation code
 * is not ready for.
 */
public enum EncounterState {
    DORMANT,
    ENGAGE,
    ATTACK_SELECT,
    TELEGRAPH,
    EXECUTE,
    RECOVERY,
    REPOSITION,
    DEFENSIVE,
    PHASE_TRANSITION,
    ENRAGED,
    LEASH_RETURN,
    DEFEATED;

    /** The states that count as "the fight is running" for arena ticking and phase reporting. */
    private static final Set<EncounterState> COMBAT = EnumSet.of(
            ENGAGE, ATTACK_SELECT, TELEGRAPH, EXECUTE, RECOVERY, REPOSITION, DEFENSIVE,
            PHASE_TRANSITION, ENRAGED);

    private static final Map<EncounterState, Set<EncounterState>> EDGES = new EnumMap<>(EncounterState.class);

    static {
        EDGES.put(DORMANT, EnumSet.of(ENGAGE));
        EDGES.put(ENGAGE, EnumSet.of(ATTACK_SELECT, PHASE_TRANSITION));
        EDGES.put(ATTACK_SELECT, EnumSet.of(TELEGRAPH, DEFENSIVE, PHASE_TRANSITION, RECOVERY));
        EDGES.put(TELEGRAPH, EnumSet.of(EXECUTE, RECOVERY));
        EDGES.put(EXECUTE, EnumSet.of(RECOVERY));
        EDGES.put(RECOVERY, EnumSet.of(REPOSITION, PHASE_TRANSITION));
        EDGES.put(REPOSITION, EnumSet.of(ATTACK_SELECT));
        EDGES.put(DEFENSIVE, EnumSet.of(RECOVERY));
        EDGES.put(PHASE_TRANSITION, EnumSet.of(ENRAGED));
        EDGES.put(ENRAGED, EnumSet.of(ATTACK_SELECT));
        EDGES.put(LEASH_RETURN, EnumSet.of(ATTACK_SELECT));
        EDGES.put(DEFEATED, EnumSet.noneOf(EncounterState.class));
    }

    public boolean isCombat() {
        return COMBAT.contains(this);
    }

    /**
     * Whether the machine may move from {@code from} to {@code to}. Death and the
     * leash yank out of any live state; losing the target drops any combat state
     * back to {@link #DORMANT}.
     */
    public static boolean canTransition(EncounterState from, EncounterState to) {
        if (from == to) return false;
        if (from == DEFEATED) return false;
        if (to == DEFEATED) return true;
        if (to == LEASH_RETURN) return from.isCombat();
        if (to == DORMANT) return from.isCombat() || from == LEASH_RETURN;
        return EDGES.getOrDefault(from, EnumSet.noneOf(EncounterState.class)).contains(to);
    }
}
