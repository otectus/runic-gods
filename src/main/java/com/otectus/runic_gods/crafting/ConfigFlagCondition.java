package com.otectus.runic_gods.crafting;

import com.google.gson.JsonObject;
import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.config.RunicGodsConfig;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;
import net.minecraftforge.common.crafting.conditions.ICondition;
import net.minecraftforge.common.crafting.conditions.IConditionSerializer;

import java.util.Map;
import java.util.function.BooleanSupplier;

/**
 * Recipe condition that mirrors a config toggle, so a disabled feature also
 * loses its recipes instead of leaving a craftable but inert item.
 */
public record ConfigFlagCondition(String flag) implements ICondition {

    public static final ResourceLocation ID = new ResourceLocation(RunicGodsMod.MODID, "config_flag");

    /** Flag names usable from recipe JSON, mapped to the config value they read. */
    private static final Map<String, BooleanSupplier> FLAGS = Map.of(
            "locator_crafting", () -> RunicGodsConfig.COMMON.locatorCraftingEnabled.get());

    @Override
    public ResourceLocation getID() {
        return ID;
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

    public static final class Serializer implements IConditionSerializer<ConfigFlagCondition> {
        public static final Serializer INSTANCE = new Serializer();

        private Serializer() {
        }

        @Override
        public void write(JsonObject json, ConfigFlagCondition condition) {
            json.addProperty("flag", condition.flag());
        }

        @Override
        public ConfigFlagCondition read(JsonObject json) {
            return new ConfigFlagCondition(GsonHelper.getAsString(json, "flag"));
        }

        @Override
        public ResourceLocation getID() {
            return ConfigFlagCondition.ID;
        }
    }
}
