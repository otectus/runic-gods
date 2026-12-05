package com.otectus.runic_gods.effect.effects;

import com.otectus.runic_gods.effect.EffectType;
import com.otectus.runic_gods.effect.EffectProfile;
import com.otectus.runic_gods.effect.TierEffect;
import net.minecraft.server.level.ServerPlayer;

/**
 * VIREN - Sustainability
 * Fractional health-point healing at server tick cadence, independent of potion regeneration.
 */
public class PassiveRegenEffect implements TierEffect {
    public static final int INTERVAL_TICKS = 5;
    public static final float MAX_HEAL_PER_SECOND = 20;
    private final float baseRegenRate;
    private final boolean scalesWithEnvironment;
    private final boolean requiresSatiation;
    private final String effectId;

    public PassiveRegenEffect(float baseRegenRate, boolean scalesWithEnvironment, boolean requiresSatiation) {
        // Direct API callers get the same bounded behavior as parsed definitions.
        this.baseRegenRate = Float.isFinite(baseRegenRate) ? Math.max(0, Math.min(MAX_HEAL_PER_SECOND, baseRegenRate)) : 0;
        this.scalesWithEnvironment = scalesWithEnvironment;
        this.requiresSatiation = requiresSatiation;
        this.effectId = "passive_regen_" + baseRegenRate;
    }

    @Override
    public EffectType getType() {
        // Keep the public classification compatible; no MobEffectInstance is granted anymore.
        return EffectType.POTION_EFFECT;
    }

    @Override
    public void apply(ServerPlayer player) {
        // The active profile is the authority. Applying/recomputing it never grants an immediate heal.
    }

    @Override
    public void remove(ServerPlayer player) {
        // No stored timer, potion claim, or accumulated catch-up healing to remove.
    }

    @Override
    public String getEffectId() {
        return effectId;
    }

    /** Health points, not hearts or vanilla regeneration amplifier levels. */
    public float healingForTicks(int elapsedTicks, int foodLevel, boolean openSky) {
        if (requiresSatiation && foodLevel < 18) return 0;
        float rate = baseRegenRate * (scalesWithEnvironment && openSky ? 2 : 1);
        return Math.min(MAX_HEAL_PER_SECOND, rate) * Math.max(0, Math.min(20, elapsedTicks)) / 20f;
    }

    /** Called only from the authoritative five-tick player cadence; conditions are sampled once per pass. */
    public static void healFromProfile(ServerPlayer player, EffectProfile profile) {
        if (!player.isAlive() || player.isSpectator() || player.getHealth() >= player.getMaxHealth()) return;
        int food = player.getFoodData().getFoodLevel();
        Boolean openSky = null;
        float amount = 0;
        for (TierEffect effect : profile.getActiveEffects()) {
            if (!(effect instanceof PassiveRegenEffect regen)) continue;
            if (regen.scalesWithEnvironment && openSky == null) openSky = player.level().canSeeSky(player.blockPosition());
            amount += regen.healingForTicks(INTERVAL_TICKS, food, Boolean.TRUE.equals(openSky));
            if (amount >= MAX_HEAL_PER_SECOND * INTERVAL_TICKS / 20f) break;
        }
        // Explicit always_on entries may add rates, but never exceed the aggregate safety cap.
        if (amount > 0) player.heal(Math.min(amount, MAX_HEAL_PER_SECOND * INTERVAL_TICKS / 20f));
    }

    public float getBaseRegenRate() {
        return baseRegenRate;
    }
}
