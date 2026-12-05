package com.otectus.runic_gods.apostasy;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.capability.PlayerDivinityCapability;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Drives the persisted trials of online players. A trial's clock is its own
 * record's active ticks, so nothing here is wall-clock time; death, logout and
 * dimension changes are handled by {@link ApostasyTrialManager} itself.
 */
@Mod.EventBusSubscriber(modid = RunicGodsMod.MODID)
public class ApostasyTrialTickHandler {

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) {
            return;
        }
        // A player on the death screen is not in the trial: its telegraph waits for the respawn.
        if (!player.isAlive() || PlayerDivinityCapability.getOrCreate(player).getTrial() == null) {
            return;
        }
        ApostasyTrialManager.playerTick(player);
        if (player.tickCount % ApostasyTrialManager.TICK_INTERVAL == 0) {
            ApostasyTrialManager.tick(player);
        }
    }
}
