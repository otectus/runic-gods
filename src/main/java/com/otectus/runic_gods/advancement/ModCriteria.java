package com.otectus.runic_gods.advancement;

import com.otectus.runic_gods.RunicGodsMod;
import net.minecraft.advancements.CriterionTrigger;
import net.minecraft.core.registries.Registries;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * The mod's custom advancement triggers, registered on {@link Registries#TRIGGER_TYPE}.
 */
public final class ModCriteria {

    public static final DeferredRegister<CriterionTrigger<?>> TRIGGERS =
            DeferredRegister.create(Registries.TRIGGER_TYPE, RunicGodsMod.MODID);

    public static final GodDefeatedTrigger GOD_DEFEATED = new GodDefeatedTrigger();
    public static final DivineMilestoneTrigger MILESTONE = new DivineMilestoneTrigger();

    public static final DeferredHolder<CriterionTrigger<?>, GodDefeatedTrigger> GOD_DEFEATED_HOLDER =
            TRIGGERS.register("god_defeated", () -> GOD_DEFEATED);
    public static final DeferredHolder<CriterionTrigger<?>, DivineMilestoneTrigger> MILESTONE_HOLDER =
            TRIGGERS.register("milestone", () -> MILESTONE);

    private ModCriteria() {
    }
}
