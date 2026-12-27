package com.otectus.runic_gods.registry;

import com.mojang.serialization.MapCodec;
import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.crafting.ConfigFlagCondition;
import net.neoforged.neoforge.common.conditions.ICondition;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

public final class ModConditions {

    public static final DeferredRegister<MapCodec<? extends ICondition>> CONDITION_CODECS =
            DeferredRegister.create(NeoForgeRegistries.CONDITION_SERIALIZERS, RunicGodsMod.MODID);

    public static final DeferredHolder<MapCodec<? extends ICondition>, MapCodec<ConfigFlagCondition>> CONFIG_FLAG =
            CONDITION_CODECS.register("config_flag", () -> ConfigFlagCondition.CODEC);

    private ModConditions() {
    }
}
