package com.otectus.runic_gods.worship;

import com.otectus.runic_gods.RunicGodsMod;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Settles online players at a bounded cadence so decay, grace and the effects
 * that depend on them stay correct without a player action. Every mutation
 * settles again on its own, so this is only the floor on how stale a state can
 * get, not the only place settlement happens.
 */
@Mod.EventBusSubscriber(modid = RunicGodsMod.MODID)
public class WorshipTickHandler {

    /** Five seconds: fine enough that a threshold crossing is never visibly late. */
    private static final int SETTLE_INTERVAL_TICKS = 100;

    /**
     * Each player is settled once per interval, on the tick their UUID picks:
     * twenty players are twenty small settlements spread over five seconds,
     * never one spike every hundred ticks.
     */
    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }

        MinecraftServer server = event.getServer();
        if (server == null) {
            return;
        }
        int slot = Math.floorMod(server.getTickCount(), SETTLE_INTERVAL_TICKS);

        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (slotOf(player.getUUID()) != slot) {
                continue;
            }
            try {
                WorshipService.settle(player, WorshipCause.DECAY_SETTLE);
            } catch (Exception e) {
                RunicGodsMod.LOGGER.error("Error settling worship state for {}",
                        player.getName().getString(), e);
            }
        }
    }

    /** The tick within each interval on which this player is settled. */
    static int slotOf(java.util.UUID player) {
        return Math.floorMod(player.hashCode(), SETTLE_INTERVAL_TICKS);
    }
}
