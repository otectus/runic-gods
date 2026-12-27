package com.otectus.runic_gods.rivalry;

import net.neoforged.neoforge.event.tick.ServerTickEvent;

import com.otectus.runic_gods.RunicGodsMod;
import net.minecraft.server.MinecraftServer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;

/**
 * Drives the LEGACY rivalry scheduler: every five minutes, the 0.2
 * follower-count pressure census and its events. Runs only when
 * {@link RivalryService#legacy()}; OFF and CONTESTS cost nothing here.
 */
@EventBusSubscriber(modid = RunicGodsMod.MODID)
public class RivalryTickHandler {

    // Check every 5 minutes (6000 ticks at 20 TPS)
    private static final int CHECK_INTERVAL_TICKS = 6000;
    private static int tickCounter = 0;

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        // Outside LEGACY nothing is scheduled at all: no counter, no pressure census, no events.
        if (!RivalryService.legacy()) {
            return;
        }

        tickCounter++;
        if (tickCounter < CHECK_INTERVAL_TICKS) {
            return;
        }
        tickCounter = 0;

        MinecraftServer server = event.getServer();
        if (server == null || server.getPlayerList().getPlayerCount() == 0) {
            return;
        }

        // Run the event scheduler
        try {
            EventScheduler.tick(server);
        } catch (Exception e) {
            RunicGodsMod.LOGGER.error("Error in rivalry tick handler", e);
        }
    }

    /**
     * Force an immediate pressure check (for debug commands).
     */
    public static void forceCheck(MinecraftServer server) {
        EventScheduler.tick(server);
    }

    /**
     * Reset the tick counter (e.g., after server restart).
     */
    public static void reset() {
        tickCounter = 0;
        EventScheduler.clearAllEvents();
    }
}
