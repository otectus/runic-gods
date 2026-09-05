package com.otectus.runic_gods.registry;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.loot.ModLoadedCondition;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.storage.loot.predicates.LootItemConditionType;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;

public final class ModLootConditions {
    public static final DeferredRegister<LootItemConditionType> LOOT_CONDITIONS =
            DeferredRegister.create(Registries.LOOT_CONDITION_TYPE, RunicGodsMod.MODID);

    /** Gates a loot entry on another mod being installed. */
    public static final RegistryObject<LootItemConditionType> MOD_LOADED =
            LOOT_CONDITIONS.register("mod_loaded",
                    () -> new LootItemConditionType(new ModLoadedCondition.ConditionSerializer()));

    private ModLootConditions() {
    }
}
