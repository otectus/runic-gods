package com.otectus.runic_gods.effect;

import com.otectus.runic_gods.capability.PlayerDivinityCapability;
import com.otectus.runic_gods.capability.PlayerDivinityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Which mob effects this mod put on a player, and which system put them there.
 *
 * Divine cleanup used to call {@code removeAllEffects()} or a bare
 * {@code removeEffect(...)}, which deletes a beacon's haste, a potion the player
 * drank and another mod's buff along with the mod's own. Every removal now goes
 * through this ledger, so an effect the mod never applied is never taken away.
 *
 * The ledger lives on the capability, so it survives a restart and a death
 * clone: an infinite tier effect written last session is still known to be ours
 * when the next reconciliation runs.
 */
public final class OwnedEffectLedger {

    /** Tier blessings, applied and removed by the effect profile. */
    public static final String SOURCE_TIER = "tier";

    /** The latent curse applied after apostasy. */
    public static final String SOURCE_CURSE = "latent_curse";

    /** Marks and hindrances applied during an apostasy trial phase. */
    public static final String SOURCE_TRIAL = "apostasy_trial";

    /** LEGACY rivalry events, released when the event expires. */
    public static final String SOURCE_RIVALRY = "rival_pressure";

    private OwnedEffectLedger() {
    }

    /**
     * Blessing potions are leased, not granted forever: a finite duration the
     * profile refreshes while the blessing holds. A lease that is no longer
     * refreshed runs out on its own, and cleanup can tell the mod's instance
     * from someone else's by its amplifier and its bounded duration.
     */
    public static final int LEASE_TICKS = 400;
    /** How often an active profile renews its leases; well inside the lease. */
    public static final int LEASE_REFRESH_TICKS = 100;

    // --- Player-facing API -------------------------------------------------

    /** Applies or renews a leased blessing effect and records ownership. */
    public static void applyLease(ServerPlayer player, String sourceId, MobEffect effect, int amplifier,
                                  boolean ambient, boolean visible) {
        player.addEffect(new MobEffectInstance(effect, LEASE_TICKS, amplifier, ambient, visible, true));
        record(player, sourceId, effect);
    }

    /**
     * Drops a leased effect's claim and removes the effect only when the active
     * instance is recognisably the lease: same amplifier, and either bounded by
     * the lease or the infinite instance a 0.2 save left behind. A stronger or
     * longer potion from elsewhere is left to run out on its own.
     */
    public static void releaseLease(ServerPlayer player, String sourceId, MobEffect effect, int amplifier) {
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

    /** Applies an effect and records this mod as its owner. */
    public static void apply(ServerPlayer player, String sourceId, MobEffectInstance instance) {
        player.addEffect(instance);
        record(player, sourceId, instance.getEffect());
    }

    /** Records ownership without applying anything. */
    public static void record(ServerPlayer player, String sourceId, MobEffect effect) {
        String id = effectId(effect);
        if (id != null) {
            recordKey(keys(player), sourceId, id);
        }
    }

    public static boolean isOwned(ServerPlayer player, MobEffect effect) {
        String id = effectId(effect);
        return id != null && isOwnedKey(keys(player), id);
    }

    /**
     * Drops one source's claim on an effect and removes the effect only if no
     * other source of ours still holds it. An effect we never recorded is left
     * exactly as it is.
     */
    public static void release(ServerPlayer player, String sourceId, MobEffect effect) {
        String id = effectId(effect);
        if (id != null && releaseKey(keys(player), sourceId, id)) {
            player.removeEffect(effect);
        }
    }

    /** Releases everything one source owns. */
    public static void releaseAll(ServerPlayer player, String sourceId) {
        removeAll(player, releaseSource(keys(player), sourceId));
    }

    /** Migrates the old passive-regeneration potion without erasing a finite replacement potion. */
    public static void releaseTierRegeneration(ServerPlayer player) {
        var regeneration = net.minecraft.world.effect.MobEffects.REGENERATION;
        String id = effectId(regeneration);
        if (id == null || !releaseKey(keys(player), SOURCE_TIER, id)) return;
        MobEffectInstance current = player.getEffect(regeneration);
        if (current == null) return;
        player.removeEffect(regeneration);
        if (current.getDuration() != MobEffectInstance.INFINITE_DURATION) {
            // Copy the visible external potion, excluding the obsolete hidden infinite tier instance.
            player.addEffect(new MobEffectInstance(regeneration, current.getDuration(), current.getAmplifier(),
                    current.isAmbient(), current.isVisible(), current.showIcon()));
        }
    }

    /** Releases every effect this mod owns, whatever applied it. */
    public static void releaseAll(ServerPlayer player) {
        removeAll(player, releaseEverySource(keys(player)));
    }

    /**
     * Removes every harmful effect on the player - the mod's own curse marks
     * included - and leaves beneficial and neutral ones alone, whoever applied
     * them. This is what a cleanse is allowed to touch.
     */
    public static void purgeAfflictions(ServerPlayer player) {
        List<MobEffect> harmful = new ArrayList<>();
        for (MobEffectInstance instance : player.getActiveEffects()) {
            if (instance.getEffect().getCategory() == MobEffectCategory.HARMFUL) {
                harmful.add(instance.getEffect());
            }
        }
        for (MobEffect effect : harmful) {
            String id = effectId(effect);
            if (id != null) {
                forgetKey(keys(player), id);
            }
            player.removeEffect(effect);
        }
    }

    // --- Key bookkeeping. Pure, so the scoping rule needs no running server. ---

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

    /**
     * Drops one claim.
     *
     * @return true when the effect is no longer owned by anything of ours and
     *         must therefore come off the player; false for an effect we never
     *         applied, which is what keeps a beacon or a drunk potion safe.
     */
    public static boolean releaseKey(Set<String> keys, String sourceId, String effectId) {
        if (!keys.remove(key(sourceId, effectId))) {
            return false;
        }
        return !isOwnedKey(keys, effectId);
    }

    /** Drops every claim one source holds; returns the effects to remove. */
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

    /** Drops every claim of ours; returns the effects to remove. */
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

    /** Drops every claim on one effect without deciding anything about the player. */
    public static void forgetKey(Set<String> keys, String effectId) {
        String suffix = "|" + effectId;
        keys.removeIf(k -> k.endsWith(suffix));
    }

    // --- Plumbing ----------------------------------------------------------

    private static void removeAll(ServerPlayer player, Set<String> effectIds) {
        for (String effectId : effectIds) {
            MobEffect effect = effectOf(effectId);
            if (effect != null) {
                player.removeEffect(effect);
            }
        }
    }

    private static Set<String> keys(ServerPlayer player) {
        PlayerDivinityData data = PlayerDivinityCapability.getOrCreate(player);
        return data.getOwnedEffectKeys();
    }

    private static String effectId(MobEffect effect) {
        ResourceLocation id = ForgeRegistries.MOB_EFFECTS.getKey(effect);
        return id == null ? null : id.toString();
    }

    private static MobEffect effectOf(String effectId) {
        ResourceLocation id = ResourceLocation.tryParse(effectId);
        return id == null ? null : ForgeRegistries.MOB_EFFECTS.getValue(id);
    }
}
