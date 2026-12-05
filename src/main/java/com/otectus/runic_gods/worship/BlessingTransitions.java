package com.otectus.runic_gods.worship;

import com.otectus.runic_gods.capability.BlessingState;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * The legal moves over {@link BlessingState}, in one table.
 *
 * Grace and trials are deliberately absent: grace is derived from favor and
 * elapsed time, and a trial is the {@code inApostasyTrial} flag on the
 * capability. Adding constants for either would rewrite a persisted enum string
 * for every existing save and widen this table for no behavioural gain.
 *
 * Every state may transition to itself (a settlement that changes nothing is
 * not an illegal move) and every state may reach {@code UNBOUND}, which is the
 * documented exit an operator unbind or a full reset takes.
 */
public final class BlessingTransitions {

    private static final Map<BlessingState, Set<BlessingState>> TABLE = new EnumMap<>(BlessingState.class);

    static {
        TABLE.put(BlessingState.UNBOUND, EnumSet.of(
                BlessingState.UNBOUND, BlessingState.ACTIVE));
        TABLE.put(BlessingState.ACTIVE, EnumSet.of(
                BlessingState.ACTIVE, BlessingState.HALTED, BlessingState.UNBOUND_COOLDOWN,
                BlessingState.MISSING_DEITY, BlessingState.UNBOUND));
        TABLE.put(BlessingState.HALTED, EnumSet.of(
                BlessingState.HALTED, BlessingState.ACTIVE, BlessingState.UNBOUND_COOLDOWN,
                BlessingState.MISSING_DEITY, BlessingState.UNBOUND));
        TABLE.put(BlessingState.UNBOUND_COOLDOWN, EnumSet.of(
                BlessingState.UNBOUND_COOLDOWN, BlessingState.UNBOUND));
        // MISSING_DEITY is recoverable: a definition that reappears settles the
        // player straight back to ACTIVE or HALTED.
        TABLE.put(BlessingState.MISSING_DEITY, EnumSet.of(
                BlessingState.MISSING_DEITY, BlessingState.ACTIVE, BlessingState.HALTED,
                BlessingState.UNBOUND_COOLDOWN, BlessingState.UNBOUND));
    }

    private BlessingTransitions() {
    }

    public static boolean isLegal(BlessingState from, BlessingState to) {
        if (from == null || to == null) {
            return false;
        }
        return TABLE.getOrDefault(from, Set.of()).contains(to);
    }

    public static Set<BlessingState> legalTargets(BlessingState from) {
        return Set.copyOf(TABLE.getOrDefault(from, Set.of()));
    }
}
