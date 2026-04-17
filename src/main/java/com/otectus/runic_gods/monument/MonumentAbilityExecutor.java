package com.otectus.runic_gods.monument;

import com.google.gson.JsonObject;
import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.capability.DivineTier;
import com.otectus.runic_gods.capability.PlayerDivinityCapability;
import com.otectus.runic_gods.capability.PlayerDivinityData;
import com.otectus.runic_gods.content.MonumentBlockEntity;
import com.otectus.runic_gods.data.GodDefinition;
import com.otectus.runic_gods.data.RunicGodsDataManager;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Dispatches monument ability execution based on the god definition's monument_ability field.
 * Each ability type has a registered handler that performs the actual effect.
 */
public final class MonumentAbilityExecutor {

    /**
     * Functional interface for monument ability handlers.
     */
    @FunctionalInterface
    public interface AbilityHandler {
        boolean execute(ServerPlayer player, MonumentBlockEntity monument, JsonObject abilityData);
    }

    private static final Map<String, AbilityHandler> HANDLERS = new HashMap<>();

    static {
        // Register all ability handlers
        MonumentAbilities.registerAll(HANDLERS);
    }

    private MonumentAbilityExecutor() {}

    /**
     * Attempts to execute the monument ability for the player's current tier.
     * Returns true if the ability was successfully executed.
     */
    public static boolean tryExecute(ServerPlayer player, MonumentBlockEntity monument) {
        Optional<PlayerDivinityData> dataOpt = PlayerDivinityCapability.get(player);
        if (dataOpt.isEmpty()) return false;

        PlayerDivinityData data = dataOpt.get();
        String godIdStr = data.getChosenGodId();
        if (godIdStr == null) return false;

        ResourceLocation godId = ResourceLocation.tryParse(godIdStr);
        if (godId == null) return false;

        GodDefinition god = RunicGodsDataManager.getGods().get(godId);
        if (god == null) return false;

        DivineTier tier = data.getCurrentTier();
        if (tier == DivineTier.NONE) {
            player.sendSystemMessage(Component.literal("You have not yet reached a blessing tier.")
                    .withStyle(ChatFormatting.RED));
            return false;
        }

        // Find the highest-tier monument ability available to the player
        JsonObject abilityData = findAbilityForTier(god, tier);
        if (abilityData == null) {
            player.sendSystemMessage(Component.literal("No monument ability available at your tier.")
                    .withStyle(ChatFormatting.GRAY));
            return false;
        }

        String abilityType = abilityData.has("type") ? abilityData.get("type").getAsString() : null;
        if (abilityType == null) {
            RunicGodsMod.LOGGER.warn("Monument ability missing 'type' field for god {}", godIdStr);
            return false;
        }

        // Check cooldown
        long cooldownSeconds = abilityData.has("cooldown") ? abilityData.get("cooldown").getAsLong() : 86400L;
        if (monument.isAbilityOnCooldown(cooldownSeconds)) {
            long remaining = monument.getAbilityCooldownRemainingSeconds(cooldownSeconds);
            long hours = remaining / 3600;
            long minutes = (remaining % 3600) / 60;
            String timeStr = hours > 0 ? hours + "h " + minutes + "m" : minutes + "m";
            player.sendSystemMessage(Component.literal("Ability on cooldown: " + timeStr + " remaining.")
                    .withStyle(ChatFormatting.GOLD));
            return false;
        }

        // Look up handler
        AbilityHandler handler = HANDLERS.get(abilityType);
        if (handler == null) {
            RunicGodsMod.LOGGER.warn("Unknown monument ability type: {}", abilityType);
            player.sendSystemMessage(Component.literal("This ability is not yet implemented.")
                    .withStyle(ChatFormatting.GRAY));
            return false;
        }

        // Execute
        boolean success = handler.execute(player, monument, abilityData);
        if (success) {
            monument.setLastAbilityUseEpochMs(System.currentTimeMillis());
            RunicGodsMod.LOGGER.debug("Player {} used monument ability '{}' at {}",
                    player.getName().getString(), abilityType, monument.getBlockPos());
        }
        return success;
    }

    /**
     * Finds the monument ability for the player's current tier by checking the god's
     * blessing tiers from highest to lowest.
     */
    private static JsonObject findAbilityForTier(GodDefinition god, DivineTier tier) {
        JsonObject blessings = god.blessings();
        if (blessings == null) return null;

        // Check from current tier down to find the best available ability
        for (int level = tier.getLevel(); level >= 1; level--) {
            DivineTier checkTier = DivineTier.fromLevel(level);
            if (checkTier == null) continue;
            String tierKey = checkTier.getTierKey();
            if (!blessings.has(tierKey)) continue;

            JsonObject tierData = blessings.getAsJsonObject(tierKey);
            if (tierData.has("monument_ability")) {
                return tierData.getAsJsonObject("monument_ability");
            }
        }
        return null;
    }
}
