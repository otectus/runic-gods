package com.otectus.runic_gods.monument;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.content.MonumentBlock;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Makes sneaking gestures reach the monument at all.
 *
 * Vanilla skips a block's own use handler whenever the player sneaks with
 * anything in either hand, and goes straight to the item: sneak-use with a
 * sigil therefore fired the sigil's rematch, and sneak-use with an apostasy
 * token did nothing, while the monument's ritual and faith-change gestures
 * never ran. Allowing the block use for a monument restores the documented
 * controls; the block itself passes on a sneak with a plain block in hand, so
 * building against a monument still places blocks.
 */
@Mod.EventBusSubscriber(modid = RunicGodsMod.MODID)
public final class MonumentInteractionHandler {

    private MonumentInteractionHandler() {
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (event.getUseBlock() == Event.Result.DENY) {
            return;
        }
        if (event.getLevel().getBlockState(event.getPos()).getBlock() instanceof MonumentBlock) {
            event.setUseBlock(Event.Result.ALLOW);
        }
    }
}
