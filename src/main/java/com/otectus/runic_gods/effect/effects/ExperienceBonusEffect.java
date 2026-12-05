package com.otectus.runic_gods.effect.effects;

import com.otectus.runic_gods.effect.EffectType;
import com.otectus.runic_gods.effect.TierEffect;
import net.minecraft.server.level.ServerPlayer;

/**
 * NYXARA - Arcane study: a bounded share added to experience the player
 * gains. Replaces the 0.2 hard-coded handler; the fraction is authored per tier.
 */
public class ExperienceBonusEffect implements TierEffect {
    private final float fraction;

    public ExperienceBonusEffect(float fraction) {
        this.fraction = Math.max(0f, Math.min(1f, fraction));
    }

    @Override
    public EffectType getType() {
        return EffectType.EVENT_TRIGGER;
    }

    @Override
    public void apply(ServerPlayer player) {
    }

    @Override
    public void remove(ServerPlayer player) {
    }

    public float fraction() {
        return fraction;
    }
}
