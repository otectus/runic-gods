package com.otectus.runic_gods.effect.effects;

import com.otectus.runic_gods.effect.EffectType;
import com.otectus.runic_gods.effect.OwnedEffectLedger;
import com.otectus.runic_gods.effect.TierEffect;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;

public class PotionTierEffect implements TierEffect, TierEffect.Leased {
    private final MobEffect effect;
    private final int amplifier;
    private final String effectId;

    public PotionTierEffect(MobEffect effect, int amplifier) {
        this.effect = effect;
        this.amplifier = amplifier;
        this.effectId = "potion_" + effect.getDescriptionId();
    }

    @Override
    public EffectType getType() {
        return EffectType.POTION_EFFECT;
    }

    /** Leased, hidden particles, icon shown; renewed by the profile while it holds. */
    @Override
    public void apply(ServerPlayer player) {
        OwnedEffectLedger.applyLease(player, OwnedEffectLedger.SOURCE_TIER, effect, amplifier, true, false);
    }

    @Override
    public void remove(ServerPlayer player) {
        OwnedEffectLedger.releaseLease(player, OwnedEffectLedger.SOURCE_TIER, effect, amplifier);
    }

    @Override
    public String getEffectId() {
        return effectId;
    }

    public MobEffect getEffect() {
        return effect;
    }

    public int getAmplifier() {
        return amplifier;
    }
}
