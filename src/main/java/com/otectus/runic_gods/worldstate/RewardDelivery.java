package com.otectus.runic_gods.worldstate;

import com.otectus.runic_gods.RunicGodsMod;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;

import java.util.List;

/**
 * Hands pending reward claims to their owner: on login, at a monument, after a
 * victory and with {@code /runic_gods rewards claim}. A claim is only marked
 * delivered once its whole stack is in the inventory; a full inventory keeps it
 * pending and says so, rather than dropping a unique item on the ground.
 */
@EventBusSubscriber(modid = RunicGodsMod.MODID)
public final class RewardDelivery {

    private RewardDelivery() {
    }

    /** @return how many claims were delivered */
    public static int deliver(ServerPlayer player) {
        if (player instanceof FakePlayer || player.getServer() == null) {
            return 0;
        }
        GodWorldState state = GodWorldState.get(player.getServer());
        List<RewardLedger.Entry> pending = state.rewards().pendingFor(player.getUUID());
        if (pending.isEmpty()) {
            return 0;
        }
        long now = player.getServer().overworld().getGameTime();
        int delivered = 0;
        int left = 0;
        for (RewardLedger.Entry entry : pending) {
            ItemStack stack = entry.stack();
            if (stack.isEmpty()) {
                // An item that no longer exists cannot be delivered; keep the receipt honest.
                state.rewards().markDelivered(entry.id(), now);
                continue;
            }
            ItemStack attempt = stack.copy();
            if (player.getInventory().add(attempt) && attempt.isEmpty()) {
                state.rewards().markDelivered(entry.id(), now);
                delivered++;
                player.sendSystemMessage(Component.translatable("runic_gods.rewards.delivered", stack.getHoverName())
                        .withStyle(ChatFormatting.GOLD));
            } else {
                if (!attempt.isEmpty() && attempt.getCount() < stack.getCount()) {
                    // Part of a stack went in: the claim keeps only the remainder.
                    state.rewards().markDelivered(entry.id(), now);
                    state.rewards().grant(entry.id() + "/rest", entry.player(), entry.godId(), entry.kind(), attempt, now);
                }
                left++;
            }
        }
        state.setDirty();
        if (left > 0) {
            player.sendSystemMessage(Component.translatable("runic_gods.rewards.pending", left)
                    .withStyle(ChatFormatting.YELLOW));
        }
        return delivered;
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            deliver(player);
        }
    }
}
