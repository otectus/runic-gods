package com.otectus.runic_gods.client;

import net.minecraft.ChatFormatting;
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
        int scarCount = holder.getPersistentData().getInt("runic_gods:scar_count");
        if (scarCount > 0) {
            tooltip.add(Component.empty());
            tooltip.add(Component.translatable("item.runic_gods.rune.scarred", scarCount)
                    .withStyle(ChatFormatting.DARK_RED));
            float healthReduction = holder.getPersistentData().getFloat("runic_gods:scar_health_reduction");
            if (healthReduction > 0) {
                tooltip.add(Component.literal("  -" + (int)(healthReduction * 100) + "% max health")
                        .withStyle(ChatFormatting.RED));
            }
        }
    }
}
