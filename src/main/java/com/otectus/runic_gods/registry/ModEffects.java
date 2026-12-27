package com.otectus.runic_gods.registry;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.effect.DeathMarkEffect;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.effect.MobEffect;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Mod-owned status effects applied by the boss encounters. */
public final class ModEffects {

    public static final DeferredRegister<MobEffect> MOB_EFFECTS =
            DeferredRegister.create(Registries.MOB_EFFECT, RunicGodsMod.MODID);

    public static final DeferredHolder<MobEffect, MobEffect> DEATH_MARK =
            MOB_EFFECTS.register("death_mark", DeathMarkEffect::new);

    private ModEffects() {
    }
}
