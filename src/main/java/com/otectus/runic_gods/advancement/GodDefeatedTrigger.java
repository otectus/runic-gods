package com.otectus.runic_gods.advancement;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.otectus.runic_gods.RunicGodsMod;
import net.minecraft.advancements.critereon.ContextAwarePredicate;
import net.minecraft.advancements.critereon.EntityPredicate;
import net.minecraft.advancements.critereon.SimpleCriterionTrigger;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

import java.util.Optional;

public class GodDefeatedTrigger extends SimpleCriterionTrigger<GodDefeatedTrigger.Instance> {

    public static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, "god_defeated");

    @Override
    public Codec<Instance> codec() {
        return Instance.CODEC;
    }

    public void trigger(ServerPlayer player, ResourceLocation godId, boolean firstKill) {
        this.trigger(player, instance -> instance.matches(godId, firstKill));
    }

    public record Instance(
            Optional<ContextAwarePredicate> player,
            Optional<ResourceLocation> god,
            Optional<Boolean> firstKill
    ) implements SimpleCriterionTrigger.SimpleInstance {

        public static final Codec<Instance> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                EntityPredicate.ADVANCEMENT_CODEC.optionalFieldOf("player").forGetter(Instance::player),
                ResourceLocation.CODEC.optionalFieldOf("god").forGetter(Instance::god),
                Codec.BOOL.optionalFieldOf("first_kill").forGetter(Instance::firstKill)
        ).apply(instance, Instance::new));

        public boolean matches(ResourceLocation godId, boolean wasFirstKill) {
            if (god.isPresent() && !god.get().equals(godId)) return false;
            return firstKill.isEmpty() || firstKill.get() == wasFirstKill;
        }
    }
}
