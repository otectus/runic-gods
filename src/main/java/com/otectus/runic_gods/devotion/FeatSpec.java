package com.otectus.runic_gods.devotion;

import java.util.List;
import java.util.Set;

/**
 * The Ascendant feat: reaching the top favor threshold makes a player eligible,
 * completing any one alternative here makes them Ascendant. Alternatives let a
 * patron offer both a combat and a peaceful road.
 */
public record FeatSpec(List<Alternative> anyOf) {

    /**
     * Every condition of one alternative must hold.
     *
     * @param allObjectives every objective the god declares, each completed at least once
     * @param objectives    these objective ids, each completed at least once
     * @param vowsKept      vows of this god kept
     * @param avatar        this god's avatar defeated
     * @param contracts     contracts of this god completed
     */
    public record Alternative(boolean allObjectives, Set<String> objectives, int vowsKept, boolean avatar,
                              int contracts) {
    }
}
