package com.otectus.runic_gods.effect.effects;

import com.otectus.runic_gods.effect.EffectProfile;
import com.otectus.runic_gods.effect.EffectType;
import com.otectus.runic_gods.effect.TierEffect;
import net.minecraft.server.level.ServerPlayer;

/**
 * VIREN - Sustainability, the bounded replacement for permanent Saturation.
 *
 * Restores {@code amount} hunger points every {@code intervalSeconds} while the
 * player's food is below {@code maxFood}. It never fills the bar and never adds
 * saturation, so food still matters; it only keeps a careful follower from
 * starving in the field.
 */
public class NourishmentEffect implements TierEffect {
    private final int intervalSeconds;
    private final int maxFood;
    private final int amount;

    public NourishmentEffect(int intervalSeconds, int maxFood, int amount) {
        this.intervalSeconds = Math.max(5, intervalSeconds);
        this.maxFood = Math.max(1, Math.min(20, maxFood));
        this.amount = Math.max(1, Math.min(4, amount));
    }

    @Override
    public EffectType getType() {
        return EffectType.NOURISHMENT;
    }

    @Override
    public void apply(ServerPlayer player) {
        // Driven by the authoritative player tick cadence; nothing to attach.
    }

    @Override
    public void remove(ServerPlayer player) {
    }

    public int intervalTicks() {
        return intervalSeconds * 20;
    }

    public int maxFood() {
        return maxFood;
    }

    public int amount() {
        return amount;
    }

    /**
     * Called on the server's five-tick cadence. Uses the player's own tick count
     * so the cadence needs no stored timer and cannot be refreshed by relogging.
     */
    public static void nourishFromProfile(ServerPlayer player, EffectProfile profile) {
        if (!player.isAlive() || player.isSpectator()) return;
        var food = player.getFoodData();
        for (TierEffect effect : profile.getActiveEffects()) {
            if (!(effect instanceof NourishmentEffect nourishment)) continue;
            if (food.getFoodLevel() >= nourishment.maxFood) continue;
            if ((player.tickCount + player.getId()) % nourishment.intervalTicks() >= 5) continue;
            food.setFoodLevel(Math.min(nourishment.maxFood, food.getFoodLevel() + nourishment.amount));
        }
    }
}
