package com.otectus.runic_gods.vfx;

import java.util.List;

/** Independent descriptor budgets: optional decoration cannot crowd out server danger geometry. */
public final class VfxAdmission {
    public static final int COSMETICS_GLOBAL = 64, COSMETICS_PER_OWNER = 8;
    // A server encounter can own 64 clouds and 64 scheduled fields, plus arena edges and its current tell.
    public static final int DANGER_GLOBAL = 512, DANGER_PER_OWNER = 144;
    public static final int ACCEPT = -1, REJECT = -2;

    public interface Entry {
        int ownerId();
        VfxEvent event();
    }

    private VfxAdmission() {}

    /** Returns an eviction index, ACCEPT, or REJECT. Equal-priority entries evict oldest first. */
    public static int victim(List<? extends Entry> entries, int owner, VfxEvent incoming) {
        boolean essential = incoming.essential();
        int owned = 0, total = 0;
        for (Entry entry : entries) {
            if (entry.event().essential() != essential) continue;
            total++;
            if (entry.ownerId() == owner) owned++;
        }
        int ownerLimit = essential ? DANGER_PER_OWNER : COSMETICS_PER_OWNER;
        int totalLimit = essential ? DANGER_GLOBAL : COSMETICS_GLOBAL;
        if (owned < ownerLimit && total < totalLimit) return ACCEPT;
        int victim = REJECT, priority = Integer.MAX_VALUE;
        for (int i = 0; i < entries.size(); i++) {
            Entry entry = entries.get(i);
            if (entry.event().essential() != essential || (owned >= ownerLimit && entry.ownerId() != owner)) continue;
            int candidatePriority = priority(entry.event());
            // Ambient refreshes cannot churn the pool. Combat cues can replace older decoration.
            if (candidatePriority <= priority(incoming) && (essential || priority(incoming) > 0)
                    && candidatePriority < priority) {
                victim = i;
                priority = candidatePriority;
            }
        }
        return victim;
    }

    private static int priority(VfxEvent event) {
        return switch (event) {
            case TELEGRAPH, PHASE, ENRAGE, DEFEAT -> 3;
            case HAZARD, WEAPON, ATTACK, IMPACT, INTERRUPT -> 2;
            case MANIFEST, SUMMON, SHIELD -> 1;
            default -> 0;
        };
    }
}
