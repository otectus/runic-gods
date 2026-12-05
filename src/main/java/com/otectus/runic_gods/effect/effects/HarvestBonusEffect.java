package com.otectus.runic_gods.effect.effects;

import com.otectus.runic_gods.effect.EffectType;
import com.otectus.runic_gods.effect.TierEffect;
import net.minecraft.server.level.ServerPlayer;

/**
 * VIREN - a chance that harvesting a fully grown crop yields one extra of its
 * main product. Data-driven replacement for the hard-coded 0.2 crop bonus; the
 * harvest handler reads the chance from the player's compiled profile.
 */
public class HarvestBonusEffect implements TierEffect {
    private final float chance;

    public HarvestBonusEffect(float chance) {
        this.chance = Math.max(0f, Math.min(1f, chance));
    }

    @Override
    public EffectType getType() {
        return EffectType.HARVEST_BONUS;
    }

    @Override
    public void apply(ServerPlayer player) {
    }

    @Override
    public void remove(ServerPlayer player) {
    }

    public float chance() {
        return chance;
    }
}
