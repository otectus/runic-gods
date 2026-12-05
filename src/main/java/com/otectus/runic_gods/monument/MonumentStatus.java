package com.otectus.runic_gods.monument;

import com.otectus.runic_gods.apostasy.ApostasyHandler;
import com.otectus.runic_gods.capability.PlayerDivinityCapability;
import com.otectus.runic_gods.capability.PlayerDivinityData;
import com.otectus.runic_gods.content.MonumentBlockEntity;
import com.otectus.runic_gods.data.GodDefinition;
import com.otectus.runic_gods.worship.WorshipCause;
import com.otectus.runic_gods.worship.WorshipResult;
import com.otectus.runic_gods.worship.WorshipService;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/**
 * The monument's status readouts. The worshipper's view is the full divine
 * status; the public view shows only what the block itself would tell any
 * passer-by, never another player's private standing.
 */
public final class MonumentStatus {

    private MonumentStatus() {
    }

    /** The worshipper's sneak-empty-hand view: the status screen, plus delivery of any waiting rewards. */
    public static void open(ServerPlayer player, MonumentBlockEntity monument) {
        com.otectus.runic_gods.worldstate.RewardDelivery.deliver(player);
        com.otectus.runic_gods.network.ModNetwork.sendStatus(player, true);
    }

    /** The same status as chat lines, for a console or a client without the screen. */
    public static void sendChat(ServerPlayer player, MonumentBlockEntity monument) {
        WorshipResult settled = WorshipService.settle(player, WorshipCause.DECAY_SETTLE);
        GodDefinition god = MonumentGestures.resolveGod(monument.getGodId());
        Component godName = god != null
                ? Component.literal(god.displayName())
                : Component.literal(String.valueOf(monument.getGodId()));

        player.sendSystemMessage(Component.translatable("runic_gods.monument.status.header", godName)
                .withStyle(ChatFormatting.GOLD));
        player.sendSystemMessage(Component.translatable("runic_gods.monument.status.favor",
                String.format("%.1f", settled.newFavor()),
                Component.translatable("runic_gods.tier." + settled.newTier().getTierKey())));
        player.sendSystemMessage(Component.translatable("runic_gods.monument.status.state",
                MonumentGestures.stateName(settled.newState())));

        if (settled.isInGrace()) {
            player.sendSystemMessage(Component.translatable("runic_gods.monument.status.grace",
                    settled.graceRemainingMs() / 60_000L));
        } else {
            player.sendSystemMessage(Component.translatable("runic_gods.monument.status.decaying"));
        }

        long cooldown = MonumentAbilityExecutor.cooldownRemainingSeconds(player, monument);
        if (cooldown < 0L) {
            player.sendSystemMessage(Component.translatable("runic_gods.monument.status.ability_none"));
        } else if (cooldown == 0L) {
            player.sendSystemMessage(Component.translatable("runic_gods.monument.status.ability_ready"));
        } else {
            player.sendSystemMessage(Component.translatable("runic_gods.monument.status.ability_cooldown",
                    cooldown / 60L));
        }

        // Unique rewards that could not be delivered wait here.
        com.otectus.runic_gods.worldstate.RewardDelivery.deliver(player);

        ApostasyHandler.ApostasyResult apostasy = ApostasyHandler.canInitiateApostasy(player, monument);
        player.sendSystemMessage(apostasy.success()
                ? Component.translatable("runic_gods.monument.status.apostasy_available")
                : Component.translatable("runic_gods.monument.status.apostasy_unavailable",
                        Component.translatable(apostasy.messageKey(), apostasy.messageArgs())));
    }

    /** What anyone may learn by looking: the deity, the owner and the access policy. */
    public static void sendPublic(ServerPlayer player, MonumentBlockEntity monument) {
        player.sendSystemMessage(Component.translatable("runic_gods.monument.public.header",
                MonumentGestures.godName(monument.getGodId())).withStyle(ChatFormatting.GOLD));
        player.sendSystemMessage(Component.translatable("runic_gods.monument.public.owner",
                monument.getOwnerName().isEmpty() ? "?" : monument.getOwnerName()));
        player.sendSystemMessage(Component.translatable("runic_gods.monument.public.access",
                Component.translatable("runic_gods.monument.access." + monument.getAccessMode().key())));
        PlayerDivinityData data = PlayerDivinityCapability.getOrCreate(player);
        if (data.getChosenGodId() == null) {
            player.sendSystemMessage(Component.translatable("runic_gods.monument.public.how_to_bind")
                    .withStyle(ChatFormatting.GRAY));
        }
    }
}
