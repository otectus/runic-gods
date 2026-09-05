package com.otectus.runic_gods.content;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.config.RunicGodsConfig;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Keeps monuments standing when the pack forbids breaking them. Creative and
 * operator players are always allowed through so a stuck monument can be cleaned up.
 */
@Mod.EventBusSubscriber(modid = RunicGodsMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class MonumentProtectionHandler {

    private MonumentProtectionHandler() {
    }

    @SubscribeEvent
    public static void onBlockBreak(BlockEvent.BreakEvent event) {
        if (RunicGodsConfig.COMMON.allowMonumentBreaking.get()) {
            return;
        }
        if (!(event.getState().getBlock() instanceof MonumentBlock)) {
            return;
        }

        Player player = event.getPlayer();
        if (player == null || player.isCreative() || player.hasPermissions(2)) {
            return;
        }

        event.setCanceled(true);
        player.displayClientMessage(Component.translatable("message.runic_gods.monument.protected"), true);
    }
}
