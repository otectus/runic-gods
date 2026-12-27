package com.otectus.runic_gods.effect.effects;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.effect.EffectType;
import com.otectus.runic_gods.effect.TierEffect;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;

import java.util.Locale;
import java.util.UUID;

public class AttributeTierEffect implements TierEffect {
    private final Attribute attribute;
    private final ResourceLocation modifierId;
    private final String modifierName;
    private final double value;
    private final AttributeModifier.Operation operation;

    public AttributeTierEffect(Attribute attribute, UUID modifierId, String modifierName,
                               double value, AttributeModifier.Operation operation) {
        this.attribute = attribute;
        this.modifierName = modifierName;
        this.modifierId = toResourceId(modifierName, modifierId);
        this.value = value;
        this.operation = operation;
    }

    public AttributeTierEffect(Attribute attribute, String modifierName, double value, AttributeModifier.Operation operation) {
        this(attribute, UUID.nameUUIDFromBytes(modifierName.getBytes()), modifierName, value, operation);
    }

    private static ResourceLocation toResourceId(String name, UUID uuid) {
        String clean = name == null ? "" : name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_./-]", "_");
        if (clean.isEmpty()) {
            clean = uuid.toString().replace('-', '_');
        }
        return ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, "tier_" + clean);
    }

    @Override
    public EffectType getType() {
        return EffectType.ATTRIBUTE_MODIFIER;
    }

    @Override
    public void apply(ServerPlayer player) {
        AttributeInstance instance = player.getAttribute(BuiltInRegistries.ATTRIBUTE.wrapAsHolder(attribute));
        if (instance != null) {
            instance.removeModifier(modifierId);
            instance.addTransientModifier(new AttributeModifier(modifierId, value, operation));
        }
    }

    @Override
    public void remove(ServerPlayer player) {
        AttributeInstance instance = player.getAttribute(BuiltInRegistries.ATTRIBUTE.wrapAsHolder(attribute));
        if (instance != null) {
            instance.removeModifier(modifierId);
        }
    }

    @Override
    public String getEffectId() {
        return "attribute_" + modifierName;
    }

    public Attribute getAttribute() {
        return attribute;
    }

    public double getValue() {
        return value;
    }

    public AttributeModifier.Operation getOperation() {
        return operation;
    }
}
