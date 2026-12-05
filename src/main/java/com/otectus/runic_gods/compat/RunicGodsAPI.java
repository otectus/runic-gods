package com.otectus.runic_gods.compat;

import com.otectus.runic_gods.util.SafeEnums;
import com.otectus.runic_gods.capability.DivineTier;
import com.otectus.runic_gods.capability.PlayerDivinityCapability;
import com.otectus.runic_gods.data.GodDefinition;
import com.otectus.runic_gods.data.RunicGodsDataManager;
import com.otectus.runic_gods.worship.WorshipCause;
import com.otectus.runic_gods.worship.WorshipRequest;
import com.otectus.runic_gods.worship.WorshipResult;
import com.otectus.runic_gods.worship.WorshipService;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.Optional;

/**
 * Public API for Runic Gods mod compatibility.
 * Use this for KubeJS scripts, addon mods, or other integrations.
 *
 * Example KubeJS usage:
 * <pre>
 * // Listen to binding event
 * ForgeEvents.onEvent('com.otectus.runic_gods.compat.RunicGodsEvents$PlayerBoundEvent', event => {
 *     let player = event.getPlayer();
 *     let godId = event.getGodId();
 *     console.log(`${player.getName()} bound to ${godId}`);
 * });
 *
 * // Check player's god
 * let godId = RunicGodsAPI.getPlayerGodId(player);
 * let tier = RunicGodsAPI.getPlayerTier(player);
 * </pre>
 */
public class RunicGodsAPI {

    /**
     * Get the god ID a player is bound to.
     * @return The god ID string, or null if unbound
     */
    @Nullable
    public static String getPlayerGodId(ServerPlayer player) {
        return PlayerDivinityCapability.getOrCreate(player).getChosenGodId();
    }

    /**
     * Get a player's current divine tier.
     */
    public static DivineTier getPlayerTier(ServerPlayer player) {
        return PlayerDivinityCapability.getOrCreate(player).getCurrentTier();
    }

    /**
     * Get a player's current favor value.
     */
    public static float getPlayerFavor(ServerPlayer player) {
        return PlayerDivinityCapability.getOrCreate(player).getFavor();
    }

    /**
     * Check if a player is bound to any god.
     */
    public static boolean isPlayerBound(ServerPlayer player) {
        return PlayerDivinityCapability.getOrCreate(player).isBound();
    }

    /**
     * Check if a player is bound to a specific god.
     */
    public static boolean isPlayerBoundTo(ServerPlayer player, String godId) {
        String currentGod = getPlayerGodId(player);
        if (currentGod == null || godId == null) return false;
        // Both sides canonicalized: "aurex" and "runic_gods:aurex" name the same god.
        return com.otectus.runic_gods.util.RunicIds.tryResolve(currentGod, com.otectus.runic_gods.RunicGodsMod.MODID)
                .equals(com.otectus.runic_gods.util.RunicIds.tryResolve(godId, com.otectus.runic_gods.RunicGodsMod.MODID));
    }

    /**
     * Check if a player has an active curse.
     */
    public static boolean hasActiveCurse(ServerPlayer player) {
        return PlayerDivinityCapability.getOrCreate(player).hasLatentCurse();
    }

    /**
     * Get a player's apostasy scar count.
     */
    public static int getScarCount(ServerPlayer player) {
        return PlayerDivinityCapability.getOrCreate(player).getScarData().getScarCount();
    }

    /**
     * Check if a player has a specific tier or higher. An unknown tier name is
     * a clear {@code false} (and is logged), never a match for everyone.
     */
    public static boolean hasTierOrHigher(ServerPlayer player, String tierName) {
        DivineTier required = SafeEnums.parse(DivineTier.class, tierName, null);
        if (required == null) {
            com.otectus.runic_gods.RunicGodsMod.LOGGER.warn("[RunicGods] API hasTierOrHigher: unknown tier '{}'", tierName);
            return false;
        }
        DivineTier current = getPlayerTier(player);
        return current.ordinal() >= required.ordinal();
    }

    /**
     * Get all loaded god IDs.
     */
    public static Collection<ResourceLocation> getAllGodIds() {
        return RunicGodsDataManager.getGods().keySet();
    }

    /**
     * Get a god definition by ID.
     */
    public static Optional<GodDefinition> getGod(String godId) {
        return com.otectus.runic_gods.util.RunicIds.tryResolve(godId, com.otectus.runic_gods.RunicGodsMod.MODID)
                .map(id -> RunicGodsDataManager.getGods().get(id));
    }

    /**
     * The public, client-safe view of a god (name, domains, thresholds, rivals,
     * offerings): the same data the HUD and the codex read, on either side.
     */
    public static Optional<com.otectus.runic_gods.data.DisplaySnapshot.GodDisplay> getGodDisplay(String godId) {
        return com.otectus.runic_gods.util.RunicIds.tryResolve(godId, com.otectus.runic_gods.RunicGodsMod.MODID)
                .map(id -> com.otectus.runic_gods.data.DisplaySnapshot.current().god(id));
    }

    /** Integration state, for addons that build on one of Runic Gods' adapters. */
    public static IntegrationRegistry.State getIntegrationState(IntegrationRegistry.Integration integration) {
        return IntegrationRegistry.state(integration);
    }

    /**
     * Get a read-only snapshot of a player's worship state.
     */
    public static PlayerWorshipView getPlayerData(ServerPlayer player) {
        return PlayerWorshipView.of(PlayerDivinityCapability.getOrCreate(player));
    }

    /**
     * Add favor to a player. The transaction settles decay, derives the tier,
     * reconciles effects and syncs; a non-finite amount is rejected.
     * @param amount Amount to add (can be negative)
     * @return the outcome, including a rejection reason when refused
     */
    public static WorshipResult addFavor(ServerPlayer player, float amount) {
        return WorshipService.submit(WorshipRequest.addFavor(player, WorshipCause.PUBLIC_API, amount));
    }

    /**
     * Set a player's favor. The value is clamped to the bound god's own range
     * rather than a fixed 0-100, since thresholds are authored per god.
     */
    public static WorshipResult setFavor(ServerPlayer player, float favor) {
        return WorshipService.submit(WorshipRequest.setFavor(player, WorshipCause.PUBLIC_API, favor));
    }
}
