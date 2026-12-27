package com.otectus.runic_gods.binding;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.content.RuneItem;
import net.minecraft.ChatFormatting;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;
import org.jetbrains.annotations.Nullable;

/**
 * Routes a rune used on an armor stand to {@link BindingService}.
 *
 * A vanilla client never reaches {@code RuneItem.interactLivingEntity} for an
 * armor stand: the stand's own precise-hit handler ({@code interactAt}) answers
 * first and consumes the click on the client, so the plain interact packet the
 * item hook needs is never sent. Forge posts {@code EntityInteractSpecific}
 * for exactly that precise hit, on both sides, before the stand sees it, so
 * the binding listens there.
 *
 * Only a rune operation is intercepted - an empty hand taking an item off a
 * stand, or any other item, still reaches vanilla untouched. Listening at LOW
 * priority without {@code receiveCanceled} means a claim or protection mod that
 * cancelled the interaction has already won.
 */
@EventBusSubscriber(modid = RunicGodsMod.MODID)
public final class RuneBindingInteractionHandler {

    private RuneBindingInteractionHandler() {
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onInteractSpecific(PlayerInteractEvent.EntityInteractSpecific event) {
        if (!(event.getTarget() instanceof ArmorStand stand)) {
            return;
        }
        Player player = event.getEntity();
        InteractionHand runeHand = runeHand(player, event.getHand(), stand);
        if (runeHand == null) {
            return;
        }

        // This is a rune operation: the stand must not try to wear the rune.
        event.setCanceled(true);
        if (player.level().isClientSide() || !(player instanceof ServerPlayer serverPlayer)) {
            event.setCancellationResult(InteractionResult.SUCCESS);
            return;
        }
        BindingService.Outcome outcome = BindingService.bind(serverPlayer, stand, runeHand);
        report(serverPlayer, outcome);
        event.setCancellationResult(outcome.success() || outcome.failure() == BindingService.Failure.DUPLICATE
                ? InteractionResult.CONSUME : InteractionResult.FAIL);
    }

    /**
     * The hand holding the rune for this click, or null when this click is not a
     * rune operation. An empty main hand defers to an offhand rune only when the
     * stand has nothing for that empty hand to take.
     */
    @Nullable
    static InteractionHand runeHand(Player player, InteractionHand eventHand, ArmorStand stand) {
        boolean mainRune = player.getMainHandItem().getItem() instanceof RuneItem;
        boolean offRune = player.getOffhandItem().getItem() instanceof RuneItem;
        if (eventHand == InteractionHand.MAIN_HAND) {
            if (mainRune) {
                return InteractionHand.MAIN_HAND;
            }
            if (player.getMainHandItem().isEmpty() && offRune && !BindingService.hasEquipment(stand)) {
                return InteractionHand.OFF_HAND;
            }
            return null;
        }
        return offRune && !mainRune ? InteractionHand.OFF_HAND : null;
    }

    static void report(ServerPlayer player, BindingService.Outcome outcome) {
        if (!outcome.success() && outcome.failure() != BindingService.Failure.DUPLICATE) {
            player.displayClientMessage(outcome.message().copy().withStyle(ChatFormatting.RED), true);
        }
    }
}
