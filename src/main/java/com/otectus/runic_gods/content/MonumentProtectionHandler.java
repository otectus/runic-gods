package com.otectus.runic_gods.content;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.config.RunicGodsConfig;
import com.otectus.runic_gods.monument.MonumentGestures;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;

/**
 * Keeps monuments standing when the pack forbids breaking them. Creative and
 * operator players are always allowed through so a stuck monument can be
 * cleaned up, and an owner who sneaks while breaking their own monument is
 * relocating it: the loot table hands the whole altar back as one item.
 */
@EventBusSubscriber(modid = RunicGodsMod.MODID, bus = EventBusSubscriber.Bus.GAME)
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
        if (event.getLevel().getBlockEntity(event.getPos()) instanceof MonumentBlockEntity monument
                && MonumentGestures.isRelocation(player, monument)) {
            return;
        }

        event.setCanceled(true);
        boolean owner = event.getLevel().getBlockEntity(event.getPos()) instanceof MonumentBlockEntity monument
                && monument.isOwner(player.getUUID());
        player.displayClientMessage(Component.translatable(owner
                ? "message.runic_gods.monument.protected_owner"
                : "message.runic_gods.monument.protected"), true);
    }
}
