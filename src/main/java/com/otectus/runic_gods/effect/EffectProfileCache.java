package com.otectus.runic_gods.effect;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.capability.BlessingState;
import com.otectus.runic_gods.capability.DivineTier;
import com.otectus.runic_gods.capability.PlayerDivinityCapability;
import com.otectus.runic_gods.capability.PlayerDivinityData;
import com.otectus.runic_gods.data.CompiledGod;
import com.otectus.runic_gods.data.GodDefinition;
import com.otectus.runic_gods.data.RunicGodsDataManager;
import com.otectus.runic_gods.util.RunicIds;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

public class EffectProfileCache {
    private static final Map<UUID, EffectProfile> cache = new ConcurrentHashMap<>();

    /**
     * What a player with no blessings has. It is cached rather than left absent
     * so a reconciliation that found nothing to apply is still a reconciliation
     * that ran - otherwise every settle would rebuild it and log about it again.
     */
    private static final EffectProfile NOTHING = new EffectProfile(List.of());

    /**
     * Generation the cached profiles were built against. A datapack reload can
     * change a god's tier effects wholesale, and nothing here would otherwise
     * notice — the profiles would stay stale until the player rebound.
     */
    private static final AtomicLong builtAgainstGeneration = new AtomicLong(-1L);

    /** Called by the reload listener after a new snapshot is committed. */
    public static void onSnapshotChanged() {
        cache.clear();
        builtAgainstGeneration.set(RunicGodsDataManager.getSnapshot().generation());
    }

    public static EffectProfile get(Player player) {
        discardIfStale();
        return cache.get(player.getUUID());
    }

    /** Cheap guard for read paths that can run before the listener fires. */
    private static void discardIfStale() {
        long current = RunicGodsDataManager.getSnapshot().generation();
        if (builtAgainstGeneration.get() != current && builtAgainstGeneration.getAndSet(current) != current) {
            cache.clear();
        }
    }

    public static void invalidate(Player player) {
        EffectProfile old = cache.remove(player.getUUID());
        if (player instanceof ServerPlayer serverPlayer) {
            OwnedEffectLedger.releaseTierRegeneration(serverPlayer);
            if (old != null) {
                for (TierEffect effect : old.getActiveEffects()) {
                    effect.remove(serverPlayer);
                }
            }
            OwnedEffectLedger.releaseAll(serverPlayer, OwnedEffectLedger.SOURCE_TIER);
        }
    }

    public static void invalidateAll() {
        cache.clear();
    }

    public static void recompute(ServerPlayer player) {
        discardIfStale();
        PlayerDivinityData data = PlayerDivinityCapability.getOrCreate(player);
        OwnedEffectLedger.releaseTierRegeneration(player);

        // Remove old effects first. The ledger sweep afterwards catches tier
        // effects this process never applied - an infinite effect written before
        // a restart has no cached profile to remove it.
        EffectProfile old = cache.get(player.getUUID());
        if (old != null) {
            for (TierEffect effect : old.getActiveEffects()) {
                effect.remove(player);
            }
        }
        OwnedEffectLedger.releaseAll(player, OwnedEffectLedger.SOURCE_TIER);

        // Check if player should have effects
        if (data.getBlessingState() != BlessingState.ACTIVE) {
            cache.put(player.getUUID(), NOTHING);
            RunicGodsMod.LOGGER.debug("Player {} has no active blessings, removing effects", player.getName().getString());
            return;
        }

        // Get god definition
        if (data.getChosenGodId() == null) {
            cache.put(player.getUUID(), NOTHING);
            return;
        }

        GodDefinition god = RunicIds.tryResolve(data.getChosenGodId(), RunicGodsMod.MODID)
                .map(id -> RunicGodsDataManager.getGods().get(id))
                .orElse(null);
        if (god == null) {
            cache.put(player.getUUID(), NOTHING);
            RunicGodsMod.LOGGER.warn("Cannot compute effects for player {} - god {} not found",
                    player.getName().getString(), data.getChosenGodId());
            return;
        }

        // Build effects for current tier
        List<TierEffect> effects = buildEffectsForTier(god, data.getCurrentTier());

        // Create new profile
        EffectProfile newProfile = new EffectProfile(effects);
        cache.put(player.getUUID(), newProfile);

        // Apply new effects
        for (TierEffect effect : effects) {
            effect.apply(player);
        }

        RunicGodsMod.LOGGER.debug("Recomputed effects for player {}: {} effects active",
                player.getName().getString(), effects.size());
    }

    /**
     * One tier, one snapshot: the profile is what the player's own tier
     * authored, never the tiers below it summed together. The effects were
     * compiled at reload; a god that failed compilation grants nothing rather
     * than whatever part of it happened to parse.
     */
    private static List<TierEffect> buildEffectsForTier(GodDefinition god, DivineTier tier) {
        CompiledGod compiled = RunicGodsDataManager.getCompiled(god.id());
        if (compiled == null) {
            RunicGodsMod.LOGGER.debug("No compiled blessings for {}; granting none", god.id());
            return List.of();
        }
        return compiled.blessings().effectsFor(tier);
    }

    public static boolean hasProfile(UUID playerId) {
        return cache.containsKey(playerId);
    }

    public static int getCacheSize() {
        return cache.size();
    }
}
