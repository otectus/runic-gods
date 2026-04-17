package com.otectus.runic_gods.compat.gods;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.capability.DivineTier;
import com.otectus.runic_gods.capability.PlayerDivinityCapability;
import com.otectus.runic_gods.capability.PlayerDivinityData;
import net.minecraft.server.level.ServerPlayer;

import java.util.Optional;

/**
 * Base class for god-specific compatibility handlers.
 * Each handler registers event listeners that only activate when the player
 * is bound to the corresponding god and at the required tier.
 */
public abstract class GodCompatHandler {

    private final String godId;
    private final String godName;

    protected GodCompatHandler(String godId, String godName) {
        this.godId = godId;
        this.godName = godName;
    }

    public String getGodId() {
        return godId;
    }

    /**
     * Called during mod init to register any Forge event listeners.
     * Implementations should check ModCompatHandler flags before registering.
     */
    public abstract void register();

    /**
     * Checks if the player is bound to this handler's god with an active blessing.
     */
    protected boolean isActiveFollower(ServerPlayer player) {
        Optional<PlayerDivinityData> dataOpt = PlayerDivinityCapability.get(player);
        if (dataOpt.isEmpty()) return false;
        PlayerDivinityData data = dataOpt.get();
        String chosen = data.getChosenGodId();
        return chosen != null && chosen.equals("runic_gods:" + godId)
                && data.getBlessingState().name().equals("ACTIVE");
    }

    /**
     * Checks if the player is an active follower at or above the given tier.
     */
    protected boolean isActiveFollowerAtTier(ServerPlayer player, DivineTier minTier) {
        Optional<PlayerDivinityData> dataOpt = PlayerDivinityCapability.get(player);
        if (dataOpt.isEmpty()) return false;
        PlayerDivinityData data = dataOpt.get();
        String chosen = data.getChosenGodId();
        return chosen != null && chosen.equals("runic_gods:" + godId)
                && data.getBlessingState().name().equals("ACTIVE")
                && data.getCurrentTier().isAtLeast(minTier);
    }

    protected void logInit(String integration) {
        RunicGodsMod.LOGGER.debug("[RunicGods] {} compat handler registered: {}", godName, integration);
    }
}
