package com.otectus.runic_gods.advancement;

import net.minecraft.advancements.CriteriaTriggers;

/**
 * The mod's custom advancement triggers. {@link CriteriaTriggers#register} is a
 * plain static map insert, so this runs straight from the mod constructor
 * rather than off a setup event.
 */
public final class ModCriteria {

    public static final GodDefeatedTrigger GOD_DEFEATED = new GodDefeatedTrigger();
    public static final DivineMilestoneTrigger MILESTONE = new DivineMilestoneTrigger();

    public static void register() {
        CriteriaTriggers.register(GOD_DEFEATED);
        CriteriaTriggers.register(MILESTONE);
    }

    private ModCriteria() {
    }
}
