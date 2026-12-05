package com.otectus.runic_gods.apostasy;

import com.otectus.runic_gods.content.MonumentBlockEntity;
import com.otectus.runic_gods.monument.PendingConfirmation;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/**
 * Sneak-use with an apostasy token: previewed, then confirmed, then paid for.
 * The cost leaves the inventory only once the departure has actually started,
 * so a double click cannot open two trials or spend two items.
 */
public final class FaithChangeGesture {

    private FaithChangeGesture() {
    }

    public static void gesture(ServerPlayer player, MonumentBlockEntity monument,
                               PendingConfirmation.MonumentToken token, ItemStack held) {
        ApostasyHandler.ApostasyResult allowed = ApostasyHandler.canInitiateApostasy(player, monument);
        if (!allowed.success()) {
            PendingConfirmation.cancel(player, token, PendingConfirmation.Action.APOSTASY);
            player.sendSystemMessage(Component.translatable(allowed.messageKey(), allowed.messageArgs())
                    .withStyle(ChatFormatting.RED));
            return;
        }

        String detail = held.getItem().getDescriptionId();
        if (!PendingConfirmation.confirm(player, token, PendingConfirmation.Action.APOSTASY, detail)) {
            player.sendSystemMessage(Component.translatable("runic_gods.monument.apostasy_preview",
                    held.getHoverName()).withStyle(ChatFormatting.RED));
            for (Component line : ApostasyHandler.preview(player)) {
                player.sendSystemMessage(line);
            }
            player.sendSystemMessage(Component.translatable("runic_gods.monument.confirm_hint")
                    .withStyle(ChatFormatting.GRAY));
            return;
        }

        ApostasyHandler.ApostasyResult result = ApostasyHandler.initiateApostasy(player, monument);
        if (result.success() && !player.getAbilities().instabuild) {
            held.shrink(1);
        }
        player.sendSystemMessage(Component.translatable(result.messageKey(), result.messageArgs()));
    }
}
