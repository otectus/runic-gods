package com.otectus.runic_gods.client;

import com.otectus.runic_gods.util.PersistentData;
import com.otectus.runic_gods.util.TextPalette;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;

import java.util.List;

/**
 * Client-only tooltip additions for the rune item. Lives here because it needs
 * the local player, and touching Minecraft.getInstance() from common code
 * class-loads LocalPlayer on a dedicated server.
 */
public final class RuneTooltipClient {

    private RuneTooltipClient() {
    }

    /** Appends the local player's scar history, if they have any. */
    public static void appendScarHistory(List<Component> tooltip) {
        Player holder = Minecraft.getInstance().player;
        if (holder == null) {
            return;
        }
        int scarCount = PersistentData.getInt(holder, "runic_gods:scar_count");
        if (scarCount > 0) {
            tooltip.add(Component.empty());
            tooltip.add(TextPalette.color(Component.translatable("item.runic_gods.rune.scarred", scarCount),
                    TextPalette.SCAR));
            float healthReduction = PersistentData.getFloat(holder, "runic_gods:scar_health_reduction");
            if (healthReduction > 0) {
                tooltip.add(TextPalette.color(Component.translatable("item.runic_gods.rune.scar_health",
                        (int) (healthReduction * 100)), TextPalette.WARNING));
            }
        }
    }
}
