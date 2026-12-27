package com.otectus.runic_gods.apostasy;

import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.capability.PlayerDivinityCapability;
import com.otectus.runic_gods.capability.PlayerDivinityData;
import com.otectus.runic_gods.time.GameClock;
import com.otectus.runic_gods.time.ServerGameClock;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;

/**
 * Handles server tick processing for latent curses.
 */
@EventBusSubscriber(modid = RunicGodsMod.MODID)
public class LatentCurseTickHandler {

    private static final int TICK_INTERVAL = 20; // Check every second

    private static final GameClock CLOCK = ServerGameClock.get();

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        

        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }

        // Only check periodically to reduce overhead
        if (player.tickCount % TICK_INTERVAL != 0) {
            return;
        }

        PlayerDivinityData data = PlayerDivinityCapability.getOrCreate(player);

        // The guard is on the metadata, not on hasLatentCurse(): the deadline
        // passing flips that to false, and guarding on it skipped the expiry
        // the moment it became due, so the curse was never lifted.
        if (!LatentCurseManager.hasCurseMetadata(data)) {
            return;
        }

        if (LatentCurseManager.isCurseExpired(data, CLOCK.currentEpochMs())) {
            LatentCurseManager.onCurseExpired(player);
            return;
        }

        // Tick curse effects
        LatentCurseManager.tickCurseEffects(player);
    }
}
