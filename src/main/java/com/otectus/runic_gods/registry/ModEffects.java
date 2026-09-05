package com.otectus.runic_gods.registry;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.effect.DeathMarkEffect;
import net.minecraft.world.effect.MobEffect;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** Mod-owned status effects applied by the boss encounters. */
public final class ModEffects {

    public static final DeferredRegister<MobEffect> MOB_EFFECTS =
            DeferredRegister.create(ForgeRegistries.MOB_EFFECTS, RunicGodsMod.MODID);

    public static final RegistryObject<MobEffect> DEATH_MARK =
            MOB_EFFECTS.register("death_mark", DeathMarkEffect::new);

    private ModEffects() {
    }
}
