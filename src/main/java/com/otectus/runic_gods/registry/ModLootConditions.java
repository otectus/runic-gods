package com.otectus.runic_gods.registry;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.loot.ModLoadedCondition;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.storage.loot.predicates.LootItemConditionType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModLootConditions {
    public static final DeferredRegister<LootItemConditionType> LOOT_CONDITIONS =
            DeferredRegister.create(Registries.LOOT_CONDITION_TYPE, RunicGodsMod.MODID);

    public static final DeferredHolder<LootItemConditionType, LootItemConditionType> MOD_LOADED =
            LOOT_CONDITIONS.register("mod_loaded",
                    () -> new LootItemConditionType(ModLoadedCondition.CODEC));

    private ModLootConditions() {
    }
}
