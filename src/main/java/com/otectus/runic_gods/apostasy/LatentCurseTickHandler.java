package com.otectus.runic_gods.apostasy;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.capability.PlayerDivinityCapability;
import com.otectus.runic_gods.capability.PlayerDivinityData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Handles server tick processing for latent curses.
 */
@Mod.EventBusSubscriber(modid = RunicGodsMod.MODID)
public class LatentCurseTickHandler {

    private static final int TICK_INTERVAL = 20; // Check every second

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }

        if (!(event.player instanceof ServerPlayer player)) {
            return;
        }

        // Only check periodically to reduce overhead
        if (player.tickCount % TICK_INTERVAL != 0) {
            return;
        }

        PlayerDivinityData data = PlayerDivinityCapability.getOrCreate(player);

        if (!data.hasLatentCurse()) {
            return;
        }

        // Check if curse has expired
        long remaining = LatentCurseManager.getRemainingCurseMs(player);
        if (remaining <= 0) {
            LatentCurseManager.onCurseExpired(player);
            return;
        }

        // Tick curse effects
        LatentCurseManager.tickCurseEffects(player);
    }
}
