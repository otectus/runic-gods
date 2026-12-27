package com.otectus.runic_gods.item;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.capability.PlayerDivinityCapability;
import com.otectus.runic_gods.capability.PlayerDivinityData;
import com.otectus.runic_gods.data.DisplayNames;
import com.otectus.runic_gods.order.OrderService;
import com.otectus.runic_gods.order.OrderStandingState;
import com.otectus.runic_gods.registry.ModItems;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Religious Order Insignia: a symbolic badge of a deity's religious order.
 * Displays order rank, grants recognition from temple acolytes and settlements,
 * and lets bearers inspect their order diplomacy with a single use.
 */
public class OrderInsigniaItem extends Item {

    public static final String TAG_GOD_ID = "GodId";
    public static final String TAG_ORDER_ID = "OrderId";

    public OrderInsigniaItem(Properties properties) {
        super(properties.stacksTo(1).rarity(Rarity.RARE));
    }

    public static ItemStack createForOrder(ResourceLocation godId, String orderId) {
        ItemStack stack = new ItemStack(ModItems.ORDER_INSIGNIA.get());
        stack.getOrCreateTag().putString(TAG_GOD_ID, godId.toString());
        stack.getOrCreateTag().putString(TAG_ORDER_ID, orderId);
        return stack;
    }

    @Nullable
    public static ResourceLocation getGodId(ItemStack stack) {
        if (!stack.hasTag() || !stack.getTag().contains(TAG_GOD_ID)) return null;
        return ResourceLocation.tryParse(stack.getTag().getString(TAG_GOD_ID));
    }

    @Nullable
    public static String getOrderId(ItemStack stack) {
        if (!stack.hasTag() || !stack.getTag().contains(TAG_ORDER_ID)) return null;
        String raw = stack.getTag().getString(TAG_ORDER_ID);
        return raw.isEmpty() ? null : raw;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide() || !(player instanceof ServerPlayer serverPlayer)) {
            return InteractionResultHolder.success(stack);
        }
        String orderId = getOrderId(stack);
        if (orderId == null) {
            ResourceLocation godId = getGodId(stack);
            orderId = godId != null ? OrderService.orderIdForGod(godId.toString()) : null;
        }
        if (orderId == null) {
            serverPlayer.displayClientMessage(Component.translatable("runic_gods.item.order_insignia.unbound")
                    .withStyle(ChatFormatting.GRAY), true);
            return InteractionResultHolder.pass(stack);
        }
        PlayerDivinityData data = PlayerDivinityCapability.getOrCreate(serverPlayer);
        int points = data.getOrders().standing(orderId);
        OrderStandingState.Rank rank = data.getOrders().rank(orderId);
        serverPlayer.sendSystemMessage(Component.translatable("runic_gods.order.insignia.status",
                OrderService.displayName(orderId),
                Component.translatable("runic_gods.order.rank." + rank.key()),
                points).withStyle(ChatFormatting.GOLD));
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public Component getName(ItemStack stack) {
        ResourceLocation godId = getGodId(stack);
        if (godId != null) {
            return Component.translatable("item.runic_gods.order_insignia.named", DisplayNames.god(godId));
        }
        return super.getName(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        ResourceLocation godId = getGodId(stack);
        if (godId != null) {
            tooltip.add(Component.translatable("runic_gods.item.order_insignia.order",
                    DisplayNames.god(godId)).withStyle(ChatFormatting.GOLD));
        }
        tooltip.add(Component.translatable("runic_gods.item.order_insignia.desc")
                .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return getGodId(stack) != null;
    }
}
