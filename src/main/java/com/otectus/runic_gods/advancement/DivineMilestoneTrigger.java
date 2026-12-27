package com.otectus.runic_gods.advancement;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.otectus.runic_gods.RunicGodsMod;
import net.minecraft.advancements.critereon.ContextAwarePredicate;
import net.minecraft.advancements.critereon.EntityPredicate;
import net.minecraft.advancements.critereon.SimpleCriterionTrigger;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

import java.util.Optional;

public class DivineMilestoneTrigger extends SimpleCriterionTrigger<DivineMilestoneTrigger.Instance> {

    public static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, "milestone");

    @Override
    public Codec<Instance> codec() {
        return Instance.CODEC;
    }

    public void trigger(ServerPlayer player, String milestone, @Nullable String godId, @Nullable String tier) {
        ResourceLocation god = godId == null ? null : ResourceLocation.tryParse(godId);
        this.trigger(player, instance -> instance.matches(milestone, god, tier));
    }

    public record Instance(
            Optional<ContextAwarePredicate> player,
            String milestone,
            Optional<ResourceLocation> god,
            Optional<String> tier
    ) implements SimpleCriterionTrigger.SimpleInstance {

        public static final Codec<Instance> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                EntityPredicate.ADVANCEMENT_CODEC.optionalFieldOf("player").forGetter(Instance::player),
                Codec.STRING.fieldOf("milestone").forGetter(Instance::milestone),
                ResourceLocation.CODEC.optionalFieldOf("god").forGetter(Instance::god),
                Codec.STRING.optionalFieldOf("tier").forGetter(Instance::tier)
        ).apply(instance, Instance::new));

        boolean matches(String fired, @Nullable ResourceLocation firedGod, @Nullable String firedTier) {
            if (!milestone.equals(fired)) return false;
            if (god.isPresent() && !god.get().equals(firedGod)) return false;
            return tier.isEmpty() || tier.get().equalsIgnoreCase(String.valueOf(firedTier));
        }
    }
}
