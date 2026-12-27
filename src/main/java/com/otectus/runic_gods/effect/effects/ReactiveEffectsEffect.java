package com.otectus.runic_gods.effect.effects;

import com.otectus.runic_gods.effect.EffectType;
import com.otectus.runic_gods.effect.TierEffect;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Short, timed vanilla effects granted in reaction to an event - taking damage
 * (Chronyx's Causality Edge) or respawning (Mortyss's ward after death). They
 * expire on their own and are never stripped by blessing cleanup, so they can
 * never take a beacon's or a potion's effect with them. An internal cooldown
 * keeps a reactive burst from becoming a permanent buff in a long fight.
 */
public class ReactiveEffectsEffect implements TierEffect {

    public enum Trigger {
        HURT,
        RESPAWN
    }

    /** One granted effect. */
    public record Grant(MobEffect effect, int amplifier, int durationTicks) {
    }

    private static final Map<String, Long> LAST_TRIGGER = new ConcurrentHashMap<>();

    private final Trigger trigger;
    private final int cooldownTicks;
    private final List<Grant> grants;
    private final String key;

    public ReactiveEffectsEffect(Trigger trigger, int cooldownTicks, List<Grant> grants, String key) {
        this.trigger = trigger;
        this.cooldownTicks = Math.max(0, cooldownTicks);
        this.grants = List.copyOf(grants);
        this.key = key;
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

    public Trigger trigger() {
        return trigger;
    }

    /** Grants the effects if this trigger is off its cooldown for the player. */
    public void fire(ServerPlayer player) {
        long now = player.level().getGameTime();
        String cooldownKey = player.getUUID() + "|" + key;
        Long last = LAST_TRIGGER.get(cooldownKey);
        if (last != null && now - last < cooldownTicks) {
            return;
        }
        LAST_TRIGGER.put(cooldownKey, now);
        for (Grant grant : grants) {
            player.addEffect(new MobEffectInstance(
                    net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.wrapAsHolder(grant.effect()),
                    grant.durationTicks(), grant.amplifier(), false, true, true));
        }
    }

    public static void forget(UUID playerId) {
        String prefix = playerId + "|";
        LAST_TRIGGER.keySet().removeIf(k -> k.startsWith(prefix));
    }

    public static void clearAll() {
        LAST_TRIGGER.clear();
    }
}
