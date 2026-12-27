package com.otectus.runic_gods.loot;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.otectus.runic_gods.registry.ModLootConditions;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.level.storage.loot.predicates.LootItemConditionType;
import net.neoforged.fml.ModList;

/**
 * Loot condition that passes only while another mod is installed, so an
 * optional-mod drop can live in the JSON table instead of in Java.
 */
public record ModLoadedCondition(String modId) implements LootItemCondition {

    public static final MapCodec<ModLoadedCondition> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            Codec.STRING.fieldOf("mod").forGetter(ModLoadedCondition::modId)
    ).apply(instance, ModLoadedCondition::new));

    @Override
    public LootItemConditionType getType() {
        return ModLootConditions.MOD_LOADED.get();
    }

    @Override
    public boolean test(LootContext context) {
        return ModList.get().isLoaded(modId);
    }
}
