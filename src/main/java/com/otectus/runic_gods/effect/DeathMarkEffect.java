package com.otectus.runic_gods.effect;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;

/**
 * Mortyss's stacking brand. The effect itself does nothing on its own - the
 * death profile reads the stack count and decides what it costs the player.
 */
public class DeathMarkEffect extends MobEffect {

    /** Mortyss's teal-void tint, dark enough to read as a curse on the HUD. */
    private static final int COLOR = 0x0F3A3A;

    public DeathMarkEffect() {
        super(MobEffectCategory.HARMFUL, COLOR);
    }
}
