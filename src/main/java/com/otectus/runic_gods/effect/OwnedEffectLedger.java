package com.otectus.runic_gods.effect;

import com.otectus.runic_gods.capability.PlayerDivinityCapability;
import com.otectus.runic_gods.capability.PlayerDivinityData;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public final class OwnedEffectLedger {

    public static final String SOURCE_TIER = "tier";
    public static final String SOURCE_CURSE = "latent_curse";
    public static final String SOURCE_TRIAL = "apostasy_trial";
    public static final String SOURCE_RIVALRY = "rival_pressure";

    public static final int LEASE_TICKS = 400;
    public static final int LEASE_REFRESH_TICKS = 100;

    private OwnedEffectLedger() {
    }

    public static void applyLease(ServerPlayer player, String sourceId, MobEffect effect, int amplifier,
                                  boolean ambient, boolean visible) {
        applyLease(player, sourceId, BuiltInRegistries.MOB_EFFECT.wrapAsHolder(effect), amplifier, ambient, visible);
    }

    public static void applyLease(ServerPlayer player, String sourceId, Holder<MobEffect> effect, int amplifier,
                                  boolean ambient, boolean visible) {
        player.addEffect(new MobEffectInstance(effect, LEASE_TICKS, amplifier, ambient, visible, true));
        record(player, sourceId, effect);
    }

    public static void releaseLease(ServerPlayer player, String sourceId, MobEffect effect, int amplifier) {
        releaseLease(player, sourceId, BuiltInRegistries.MOB_EFFECT.wrapAsHolder(effect), amplifier);
    }

    public static void releaseLease(ServerPlayer player, String sourceId, Holder<MobEffect> effect, int amplifier) {
        String id = effectId(effect);
        if (id == null || !releaseKey(keys(player), sourceId, id)) {
            return;
        }
        MobEffectInstance current = player.getEffect(effect);
        if (current == null) {
            return;
        }
        boolean ours = current.getAmplifier() == amplifier
                && (current.isInfiniteDuration() || current.getDuration() <= LEASE_TICKS + LEASE_REFRESH_TICKS);
        if (ours) {
            player.removeEffect(effect);
        }
    }

    public static void apply(ServerPlayer player, String sourceId, MobEffectInstance instance) {
        player.addEffect(instance);
        record(player, sourceId, instance.getEffect());
    }

    public static void record(ServerPlayer player, String sourceId, MobEffect effect) {
        record(player, sourceId, BuiltInRegistries.MOB_EFFECT.wrapAsHolder(effect));
    }

    public static void record(ServerPlayer player, String sourceId, Holder<MobEffect> effect) {
        String id = effectId(effect);
        if (id != null) {
            recordKey(keys(player), sourceId, id);
        }
    }

    public static boolean isOwned(ServerPlayer player, MobEffect effect) {
        return isOwned(player, BuiltInRegistries.MOB_EFFECT.wrapAsHolder(effect));
    }

    public static boolean isOwned(ServerPlayer player, Holder<MobEffect> effect) {
        String id = effectId(effect);
        return id != null && isOwnedKey(keys(player), id);
    }

    public static void release(ServerPlayer player, String sourceId, MobEffect effect) {
        release(player, sourceId, BuiltInRegistries.MOB_EFFECT.wrapAsHolder(effect));
    }

    public static void release(ServerPlayer player, String sourceId, Holder<MobEffect> effect) {
        String id = effectId(effect);
        if (id != null && releaseKey(keys(player), sourceId, id)) {
            player.removeEffect(effect);
        }
    }

    public static void releaseAll(ServerPlayer player, String sourceId) {
        removeAll(player, releaseSource(keys(player), sourceId));
    }

    public static void releaseTierRegeneration(ServerPlayer player) {
        Holder<MobEffect> regeneration = MobEffects.REGENERATION;
        String id = effectId(regeneration);
        if (id == null || !releaseKey(keys(player), SOURCE_TIER, id)) return;
        MobEffectInstance current = player.getEffect(regeneration);
        if (current == null) return;
        player.removeEffect(regeneration);
        if (current.getDuration() != MobEffectInstance.INFINITE_DURATION) {
            player.addEffect(new MobEffectInstance(regeneration, current.getDuration(), current.getAmplifier(),
                    current.isAmbient(), current.isVisible(), current.showIcon()));
        }
    }

    public static void releaseAll(ServerPlayer player) {
        removeAll(player, releaseEverySource(keys(player)));
    }

    public static void purgeAfflictions(ServerPlayer player) {
        List<Holder<MobEffect>> harmful = new ArrayList<>();
        for (MobEffectInstance instance : player.getActiveEffects()) {
            if (instance.getEffect().value().getCategory() == MobEffectCategory.HARMFUL) {
                harmful.add(instance.getEffect());
            }
        }
        for (Holder<MobEffect> effect : harmful) {
            String id = effectId(effect);
            if (id != null) {
                forgetKey(keys(player), id);
            }
            player.removeEffect(effect);
        }
    }

    // --- Key bookkeeping ---

    public static String key(String sourceId, String effectId) {
        return sourceId + "|" + effectId;
    }

    public static boolean isOwnedKey(Set<String> keys, String effectId) {
        String suffix = "|" + effectId;
        return keys.stream().anyMatch(k -> k.endsWith(suffix));
    }

    public static void recordKey(Set<String> keys, String sourceId, String effectId) {
        keys.add(key(sourceId, effectId));
    }

    public static boolean releaseKey(Set<String> keys, String sourceId, String effectId) {
        if (!keys.remove(key(sourceId, effectId))) {
            return false;
        }
        return !isOwnedKey(keys, effectId);
    }

    public static Set<String> releaseSource(Set<String> keys, String sourceId) {
        String prefix = sourceId + "|";
        Set<String> claimed = new LinkedHashSet<>();
        for (String stored : new ArrayList<>(keys)) {
            if (stored.startsWith(prefix)) {
                claimed.add(stored.substring(prefix.length()));
            }
        }
        Set<String> removable = new LinkedHashSet<>();
        for (String effectId : claimed) {
            if (releaseKey(keys, sourceId, effectId)) {
                removable.add(effectId);
            }
        }
        return removable;
    }

    public static Set<String> releaseEverySource(Set<String> keys) {
        Set<String> removable = new LinkedHashSet<>();
        for (String stored : new ArrayList<>(keys)) {
            int split = stored.indexOf('|');
            if (split >= 0) {
                removable.add(stored.substring(split + 1));
            }
            keys.remove(stored);
        }
        return removable;
    }

    public static void forgetKey(Set<String> keys, String effectId) {
        String suffix = "|" + effectId;
        keys.removeIf(k -> k.endsWith(suffix));
    }

    private static void removeAll(ServerPlayer player, Set<String> effectIds) {
        for (String effectId : effectIds) {
            ResourceLocation id = ResourceLocation.tryParse(effectId);
            if (id != null) {
                BuiltInRegistries.MOB_EFFECT.getHolder(id).ifPresent(player::removeEffect);
            }
        }
    }

    private static Set<String> keys(ServerPlayer player) {
        PlayerDivinityData data = PlayerDivinityCapability.getOrCreate(player);
        return data.getOwnedEffectKeys();
    }

    private static String effectId(Holder<MobEffect> effect) {
        ResourceLocation id = BuiltInRegistries.MOB_EFFECT.getKey(effect.value());
        return id == null ? null : id.toString();
    }
}
