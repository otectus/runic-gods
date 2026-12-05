package com.otectus.runic_gods.offering;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;

/**
 * The 0.2 entry points, kept so add-ons that call them still link.
 *
 * Every call goes through {@link OfferingService}: the stack must be one the
 * player is holding, because 0.3 consumes exactly the evaluated units from the
 * live hand and nowhere else.
 *
 * @deprecated since 0.3.0; use {@link OfferingService#evaluate} and {@link OfferingService#commit}.
 */
@Deprecated
public class OfferingProcessor {

    /** What an offering would cost and earn, computed without touching anything. */
    public record Preview(boolean valid, Component message, float favorValue, int count) {
        public static Preview invalid(Component message) {
            return new Preview(false, message, 0f, 0);
        }
    }

    public record OfferingResult(boolean successful, Component message, float favorGained) {
        public static OfferingResult success(Component message, float favorGained) {
            return new OfferingResult(true, message, favorGained);
        }

        public static OfferingResult fail(Component message) {
            return new OfferingResult(false, message, 0f);
        }
    }

    public static Preview preview(ServerPlayer player, ItemStack offering, int count) {
        OfferingEvaluation evaluation = OfferingService.evaluate(player, offering, count);
        if (evaluation.refused()) {
            return Preview.invalid(evaluation.refusal());
        }
        return new Preview(true, Component.translatable("runic_gods.offering.preview",
                evaluation.accepted(), offering.getHoverName(), evaluation.god().displayName(),
                String.format("%.1f", evaluation.favorGain())), evaluation.favor(), evaluation.accepted());
    }

    public static OfferingResult processOffering(ServerPlayer player, ItemStack offering) {
        return processOffering(player, offering, offering.getCount());
    }

    public static OfferingResult processOffering(ServerPlayer player, ItemStack offering, int count) {
        InteractionHand hand = player.getMainHandItem() == offering ? InteractionHand.MAIN_HAND
                : player.getOffhandItem() == offering ? InteractionHand.OFF_HAND : null;
        if (hand == null) {
            return OfferingResult.fail(Component.translatable("runic_gods.offering.changed"));
        }
        OfferingService.Result result = OfferingService.commit(player, hand, count);
        return result.successful()
                ? OfferingResult.success(result.message(), result.favorGained())
                : OfferingResult.fail(result.message());
    }
}
