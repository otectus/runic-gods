package com.otectus.runic_gods.loot;

import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonObject;
import com.google.gson.JsonSerializationContext;
import com.otectus.runic_gods.registry.ModLootConditions;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.Serializer;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.level.storage.loot.predicates.LootItemConditionType;
import net.minecraftforge.fml.ModList;

/**
 * Loot condition that passes only while another mod is installed, so an
 * optional-mod drop can live in the JSON table instead of in Java.
 * <p>
 * {@code {"condition": "runic_gods:mod_loaded", "mod": "simplyswords"}}
 */
public record ModLoadedCondition(String modId) implements LootItemCondition {

    @Override
    public LootItemConditionType getType() {
        return ModLootConditions.MOD_LOADED.get();
    }

    @Override
    public boolean test(LootContext context) {
        return ModList.get().isLoaded(modId);
    }

    public static class ConditionSerializer implements Serializer<ModLoadedCondition> {
        @Override
        public void serialize(JsonObject json, ModLoadedCondition condition, JsonSerializationContext ctx) {
            json.addProperty("mod", condition.modId());
        }

        @Override
        public ModLoadedCondition deserialize(JsonObject json, JsonDeserializationContext ctx) {
            return new ModLoadedCondition(GsonHelper.getAsString(json, "mod"));
        }
    }
}
