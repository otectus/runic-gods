package com.otectus.runic_gods.effect.effects;

import com.otectus.runic_gods.effect.EffectProfile;
import com.otectus.runic_gods.effect.EffectType;
import com.otectus.runic_gods.effect.TierEffect;
import net.minecraft.server.level.ServerPlayer;

/**
 * AUREX - Permanence
 * Reduces durability loss on items. The multiplier is applied to damage taken by items.
 * A multiplier of 0.5 means items take half damage.
 */
public class DurabilityMultiplierEffect implements TierEffect, EffectProfile.MultiplierEffect {
    private final float multiplier;
    private final String effectId;

    public DurabilityMultiplierEffect(float multiplier) {
        this.multiplier = multiplier;
        this.effectId = "durability_mult_" + multiplier;
    }

    @Override
    public EffectType getType() {
        return EffectType.DURABILITY_MULTIPLIER;
    }

    @Override
    public void apply(ServerPlayer player) {
        // ItemStackDurabilityMixin reads the cached profile at the vanilla damage boundary.
    }

    @Override
    public void remove(ServerPlayer player) {
        // Removing the cached profile immediately removes protection.
    }

    @Override
    public float getMultiplier() {
        return multiplier;
    }

    @Override
    public String getEffectId() {
        return effectId;
    }
}
