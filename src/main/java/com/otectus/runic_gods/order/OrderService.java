package com.otectus.runic_gods.order;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.capability.CapabilityHandler;
import com.otectus.runic_gods.capability.PlayerDivinityCapability;
import com.otectus.runic_gods.capability.PlayerDivinityData;
import com.otectus.runic_gods.compat.RunicGodsEvents;
import com.otectus.runic_gods.data.RunicGodsDataManager;
import com.otectus.runic_gods.item.OrderInsigniaItem;
import com.otectus.runic_gods.util.RunicIds;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.items.ItemHandlerHelper;
import org.jetbrains.annotations.Nullable;

/**
 * Manages Religious Order standing, rank progression, rivalry diplomacy, and
 * Order Insignia issuance. Players may gain order standing regardless of patron
 * status, and rival order friction is strictly capped and non-punitive.
 */
public final class OrderService {

    private OrderService() {
    }

    public static String orderIdForGod(@Nullable String godId) {
        if (godId == null || godId.isEmpty()) return "";
        for (ReligiousOrderDefinition def : RunicGodsDataManager.getOrders().values()) {
            if (def.godId().toString().equals(godId)) {
                return def.id().toString();
            }
        }
        String bare = godId.contains(":") ? godId.substring(godId.indexOf(':') + 1) : godId;
        return RunicGodsMod.MODID + ":order_" + bare;
    }

    @Nullable
    public static ReligiousOrderDefinition definition(String orderId) {
        ResourceLocation id = RunicIds.tryResolve(orderId, RunicGodsMod.MODID).orElse(null);
        return id == null ? null : RunicGodsDataManager.getOrders().get(id);
    }

    public static Component displayName(String orderId) {
        ReligiousOrderDefinition def = definition(orderId);
        if (def != null) {
            return Component.translatable(def.nameKey());
        }
        return Component.literal(orderId);
    }

    public static void grantStanding(ServerPlayer player, String orderId, int amount) {
        if (orderId == null || orderId.isEmpty() || amount == 0) return;
        PlayerDivinityData data = PlayerDivinityCapability.getOrCreate(player);
        OrderStandingState orders = data.getOrders();
        OrderStandingState.Rank oldRank = orders.rank(orderId);
        int nextPoints = orders.addStanding(orderId, amount);
        OrderStandingState.Rank newRank = orders.rank(orderId);

        // Gentle diplomatic rivalry friction: advancing one order nudges rival orders down slightly (-25%, capped).
        ReligiousOrderDefinition def = definition(orderId);
        if (amount > 0 && def != null) {
            int friction = Math.max(1, amount / 4);
            for (ResourceLocation rivalOrder : def.rivalOrderIds()) {
                int current = orders.standing(rivalOrder.toString());
                if (current > -40) {
                    orders.addStanding(rivalOrder.toString(), -friction);
                }
            }
        }

        if (newRank.ordinal() > oldRank.ordinal()) {
            player.sendSystemMessage(Component.translatable("runic_gods.order.promoted",
                    displayName(orderId),
                    Component.translatable("runic_gods.order.rank." + newRank.key()),
                    nextPoints).withStyle(ChatFormatting.GOLD));
            MinecraftForge.EVENT_BUS.post(new RunicGodsEvents.OrderRankChangedEvent(
                    player, orderId, oldRank.key(), newRank.key()));
            com.otectus.runic_gods.compat.mca.McaEcosystemCompat.publishOrderRankChanged(player, orderId, newRank);
        }
        CapabilityHandler.syncToClient(player);
    }

    public static Component joinOrder(ServerPlayer player, String orderId) {
        ReligiousOrderDefinition def = definition(orderId);
        if (def == null) {
            return Component.translatable("runic_gods.order.unknown", orderId).withStyle(ChatFormatting.RED);
        }
        PlayerDivinityData data = PlayerDivinityCapability.getOrCreate(player);
        data.getOrders().setActiveOrderId(def.id().toString());
        if (data.getOrders().standing(def.id().toString()) < OrderStandingState.Rank.SUPPLICANT.threshold()) {
            grantStanding(player, def.id().toString(), OrderStandingState.Rank.SUPPLICANT.threshold());
        }
        CapabilityHandler.syncToClient(player);
        return Component.translatable("runic_gods.order.joined", displayName(def.id().toString()))
                .withStyle(ChatFormatting.GOLD);
    }

    public static boolean grantInsigniaIfEligible(ServerPlayer player, String orderId) {
        ReligiousOrderDefinition def = definition(orderId);
        if (def == null) return false;
        PlayerDivinityData data = PlayerDivinityCapability.getOrCreate(player);
        if (data.getOrders().rank(orderId) == OrderStandingState.Rank.OUTSIDER) return false;
        if (data.getOrders().hasClaimedInsignia(orderId)) return false;
        data.getOrders().markInsigniaClaimed(orderId);
        ItemHandlerHelper.giveItemToPlayer(player, OrderInsigniaItem.createForOrder(def.godId(), orderId));
        player.sendSystemMessage(Component.translatable("runic_gods.order.insignia.granted", displayName(orderId))
                .withStyle(ChatFormatting.GOLD));
        CapabilityHandler.syncToClient(player);
        return true;
    }
}
