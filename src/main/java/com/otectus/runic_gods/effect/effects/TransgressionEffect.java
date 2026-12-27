package com.otectus.runic_gods.effect.effects;

import com.otectus.runic_gods.effect.EffectType;
import com.otectus.runic_gods.effect.OwnedEffectLedger;
import com.otectus.runic_gods.effect.TierEffect;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;

/**
 * NYXARA - Transgression
 * Rule-bending effects with side effects. Power at a cost.
 * Can include night vision with light weakness, invisibility with noise, etc.
 */
public class TransgressionEffect implements TierEffect, TierEffect.Leased {

    public enum TransgressionType {
        SHADOW_SIGHT,      // Night vision but weakness in bright light
        PHASE_WALK,        // No fall damage but hunger cost
        SOUL_LEECH,        // Lifesteal but visible health decay particles
        VOID_TOUCH,        // Extra damage but self-damage risk
        ETHEREAL_FORM      // Invisibility with drawbacks
    }

    private final TransgressionType type;
    private final int amplifier;
    private final float sideEffectIntensity;
    private final String effectId;

    public TransgressionEffect(TransgressionType type, int amplifier, float sideEffectIntensity) {
        this.type = type;
        this.amplifier = amplifier;
        this.sideEffectIntensity = sideEffectIntensity;
        this.effectId = "transgression_" + type.name().toLowerCase() + "_" + amplifier;
    }

    @Override
    public EffectType getType() {
        return EffectType.TRANSGRESSION;
    }

    /** The vanilla effect this transgression leases, or null for the damage-hook kinds. */
    private net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect> leasedEffect() {
        return switch (type) {
            case SHADOW_SIGHT -> MobEffects.NIGHT_VISION;
            case PHASE_WALK -> MobEffects.SLOW_FALLING;
            case ETHEREAL_FORM -> MobEffects.INVISIBILITY;
            case SOUL_LEECH, VOID_TOUCH -> null;
        };
    }

    @Override
    public void apply(ServerPlayer player) {
        var effect = leasedEffect();
        if (effect != null) {
            OwnedEffectLedger.applyLease(player, OwnedEffectLedger.SOURCE_TIER, effect, amplifier, true, false);
        }
    }

    @Override
    public void remove(ServerPlayer player) {
        var effect = leasedEffect();
        if (effect != null) {
            OwnedEffectLedger.releaseLease(player, OwnedEffectLedger.SOURCE_TIER, effect, amplifier);
        }
    }

    @Override
    public String getEffectId() {
        return effectId;
    }

    public TransgressionType getTransgressionType() {
        return type;
    }

    public int getAmplifier() {
        return amplifier;
    }

    public float getSideEffectIntensity() {
        return sideEffectIntensity;
    }
}
