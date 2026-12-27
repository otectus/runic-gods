package com.otectus.runic_gods.crafting;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.config.RunicGodsConfig;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.common.conditions.ICondition;

import java.util.Map;
import java.util.function.BooleanSupplier;

/**
 * Recipe condition that mirrors a config toggle, so a disabled feature also
 * loses its recipes instead of leaving a craftable but inert item.
 */
public record ConfigFlagCondition(String flag) implements ICondition {

    public static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, "config_flag");

    public static final MapCodec<ConfigFlagCondition> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            Codec.STRING.fieldOf("flag").forGetter(ConfigFlagCondition::flag)
    ).apply(instance, ConfigFlagCondition::new));

    private static final Map<String, BooleanSupplier> FLAGS = Map.of(
            "locator_crafting", () -> RunicGodsConfig.COMMON.locatorCraftingEnabled.get());

    @Override
    public MapCodec<? extends ICondition> codec() {
        return CODEC;
    }

    @Override
    public boolean test(IContext context) {
        BooleanSupplier supplier = FLAGS.get(flag);
        if (supplier == null) {
            RunicGodsMod.LOGGER.warn("Unknown config_flag '{}' in recipe condition - treating as disabled", flag);
            return false;
        }
        return supplier.getAsBoolean();
    }
}
