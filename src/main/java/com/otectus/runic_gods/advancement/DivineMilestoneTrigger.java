package com.otectus.runic_gods.advancement;

import com.google.gson.JsonObject;
import com.otectus.runic_gods.RunicGodsMod;
import net.minecraft.advancements.critereon.AbstractCriterionTriggerInstance;
import net.minecraft.advancements.critereon.ContextAwarePredicate;
import net.minecraft.advancements.critereon.DeserializationContext;
import net.minecraft.advancements.critereon.SerializationContext;
import net.minecraft.advancements.critereon.SimpleCriterionTrigger;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.GsonHelper;
import org.jetbrains.annotations.Nullable;

/**
 * {@code runic_gods:milestone}: a moment on the faith path - a binding, a
 * tier reached, a first offering or prayer, a devotion completed, a vow kept,
 * the Ascendant feat, a departure, a Return, an atonement, a rival contest
 * won, a reconciliation. Datapacks and quest mods match it by
 * {@code milestone}, and optionally by {@code god} and {@code tier}.
 */
public class DivineMilestoneTrigger extends SimpleCriterionTrigger<DivineMilestoneTrigger.Instance> {

    public static final ResourceLocation ID = new ResourceLocation(RunicGodsMod.MODID, "milestone");

    @Override
    public ResourceLocation getId() {
        return ID;
    }

    @Override
    protected Instance createInstance(JsonObject json, ContextAwarePredicate player, DeserializationContext context) {
        return new Instance(player, GsonHelper.getAsString(json, "milestone"),
                json.has("god") ? new ResourceLocation(GsonHelper.getAsString(json, "god")) : null,
                json.has("tier") ? GsonHelper.getAsString(json, "tier") : null);
    }

    public void trigger(ServerPlayer player, String milestone, @Nullable String godId, @Nullable String tier) {
        ResourceLocation god = godId == null ? null : ResourceLocation.tryParse(godId);
        this.trigger(player, instance -> instance.matches(milestone, god, tier));
    }

    public static class Instance extends AbstractCriterionTriggerInstance {
        private final String milestone;
        @Nullable
        private final ResourceLocation god;
        @Nullable
        private final String tier;

        public Instance(ContextAwarePredicate player, String milestone, @Nullable ResourceLocation god, @Nullable String tier) {
            super(ID, player);
            this.milestone = milestone;
            this.god = god;
            this.tier = tier;
        }

        boolean matches(String fired, @Nullable ResourceLocation firedGod, @Nullable String firedTier) {
            if (!milestone.equals(fired)) return false;
            if (god != null && !god.equals(firedGod)) return false;
            return tier == null || tier.equalsIgnoreCase(String.valueOf(firedTier));
        }

        @Override
        public JsonObject serializeToJson(SerializationContext context) {
            JsonObject json = super.serializeToJson(context);
            json.addProperty("milestone", milestone);
            if (god != null) json.addProperty("god", god.toString());
            if (tier != null) json.addProperty("tier", tier);
            return json;
        }
    }
}
