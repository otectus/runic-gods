package com.otectus.runic_gods.advancement;

import com.google.gson.JsonObject;
import com.otectus.runic_gods.RunicGodsMod;
import net.minecraft.advancements.critereon.AbstractCriterionTriggerInstance;
import net.minecraft.advancements.critereon.ContextAwarePredicate;
import net.minecraft.advancements.critereon.DeserializationContext;
import net.minecraft.advancements.critereon.SimpleCriterionTrigger;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.GsonHelper;
import org.jetbrains.annotations.Nullable;

/**
 * Fires when a player who took part in a god boss kill is credited with it.
 * Both conditions are optional: omit {@code god} to match any god, omit
 * {@code first_kill} to match regardless of whether it was that player's first.
 */
public class GodDefeatedTrigger extends SimpleCriterionTrigger<GodDefeatedTrigger.Instance> {

    public static final ResourceLocation ID = new ResourceLocation(RunicGodsMod.MODID, "god_defeated");

    @Override
    public ResourceLocation getId() {
        return ID;
    }

    @Override
    protected Instance createInstance(JsonObject json, ContextAwarePredicate player,
                                      DeserializationContext context) {
        ResourceLocation god = json.has("god")
                ? new ResourceLocation(GsonHelper.getAsString(json, "god")) : null;
        Boolean firstKill = json.has("first_kill")
                ? GsonHelper.getAsBoolean(json, "first_kill") : null;
        return new Instance(player, god, firstKill);
    }

    public void trigger(ServerPlayer player, ResourceLocation godId, boolean firstKill) {
        this.trigger(player, instance -> instance.matches(godId, firstKill));
    }

    public static class Instance extends AbstractCriterionTriggerInstance {
        @Nullable
        private final ResourceLocation god;
        @Nullable
        private final Boolean firstKill;

        public Instance(ContextAwarePredicate player, @Nullable ResourceLocation god,
                        @Nullable Boolean firstKill) {
            super(ID, player);
            this.god = god;
            this.firstKill = firstKill;
        }

        public boolean matches(ResourceLocation godId, boolean wasFirstKill) {
            if (god != null && !god.equals(godId)) return false;
            return firstKill == null || firstKill == wasFirstKill;
        }

        @Override
        public JsonObject serializeToJson(net.minecraft.advancements.critereon.SerializationContext context) {
            JsonObject json = super.serializeToJson(context);
            if (god != null) json.addProperty("god", god.toString());
            if (firstKill != null) json.addProperty("first_kill", firstKill);
            return json;
        }
    }
}
