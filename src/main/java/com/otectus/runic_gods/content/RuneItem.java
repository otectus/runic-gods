package com.otectus.runic_gods.content;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.binding.BindingService;
import com.otectus.runic_gods.data.GodDefinition;
import com.otectus.runic_gods.data.RunicGodsDataManager;
import com.otectus.runic_gods.registry.ModItems;
import com.otectus.runic_gods.util.ClientDist;
import com.otectus.runic_gods.util.ItemDataUtil;
import com.otectus.runic_gods.util.RunicIds;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Optional;

public class RuneItem extends Item {
    public static final String TAG_GOD_ID = "GodId";

    public RuneItem(Properties properties) {
        super(properties);
    }

    public static Optional<ResourceLocation> getGodId(ItemStack stack) {
        String id = ItemDataUtil.getGodIdRaw(stack);
        if (id != null) {
            return RunicIds.tryResolve(id, RunicGodsMod.MODID);
        }
        return Optional.empty();
    }

    public static boolean hasGodIdTag(ItemStack stack) {
        return ItemDataUtil.getGodIdRaw(stack) != null;
    }

    public static String rawGodId(ItemStack stack) {
        String raw = ItemDataUtil.getGodIdRaw(stack);
        return raw != null ? raw : "";
    }

    public static void setGodId(ItemStack stack, ResourceLocation godId) {
        ItemDataUtil.setGodIdRaw(stack, godId.toString());
    }

    public static ItemStack createForGod(ResourceLocation godId) {
        ItemStack stack = new ItemStack(ModItems.RUNE.get());
        setGodId(stack, godId);
        return stack;
    }

    @Nullable
    public static GodDefinition getGodDefinition(ItemStack stack) {
        return getGodId(stack)
                .map(id -> RunicGodsDataManager.getGods().get(id))
                .orElse(null);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);

        GodDefinition god = getGodDefinition(stack);
        if (god != null) {
            tooltip.add(Component.translatable("item.runic_gods.rune.bound_to", god.displayName())
                    .withStyle(ChatFormatting.GOLD));

            if (!god.domains().isEmpty()) {
                String domains = String.join(", ", god.domains());
                tooltip.add(Component.translatable("item.runic_gods.rune.domains", domains)
                        .withStyle(ChatFormatting.GRAY));
            }

            if (!god.philosophy().isEmpty()) {
                tooltip.add(Component.literal("\"" + god.philosophy() + "\"")
                        .withStyle(ChatFormatting.ITALIC, ChatFormatting.DARK_PURPLE));
            }
        } else {
            Optional<ResourceLocation> godId = getGodId(stack);
            if (godId.isPresent()) {
                tooltip.add(Component.translatable("item.runic_gods.rune.unknown_god", godId.get().toString())
                        .withStyle(ChatFormatting.RED));
            } else if (hasGodIdTag(stack)) {
                tooltip.add(Component.translatable("item.runic_gods.rune.corrupt_id", rawGodId(stack))
                        .withStyle(ChatFormatting.RED));
            } else {
                tooltip.add(Component.translatable("item.runic_gods.rune.unbound")
                        .withStyle(ChatFormatting.GRAY));
            }
        }
        tooltip.add(Component.translatable("item.runic_gods.rune.tooltip")
                .withStyle(ChatFormatting.DARK_GRAY));

        if (context.level() != null && context.level().isClientSide()) {
            ClientDist.run(() -> () -> com.otectus.runic_gods.client.RuneTooltipClient.appendScarHistory(tooltip));
        }
    }

    @Override
    public Component getName(ItemStack stack) {
        GodDefinition god = getGodDefinition(stack);
        if (god != null) {
            return Component.translatable("item.runic_gods.rune.named", god.displayName());
        }
        return super.getName(stack);
    }

    @Override
    public InteractionResult interactLivingEntity(ItemStack stack, Player player, LivingEntity target, InteractionHand hand) {
        if (!(target instanceof ArmorStand armorStand)) {
            return InteractionResult.PASS;
        }
        if (player.level().isClientSide()) {
            return InteractionResult.SUCCESS;
        }
        if (!(player instanceof net.minecraft.server.level.ServerPlayer serverPlayer)) {
            return InteractionResult.PASS;
        }
        BindingService.Outcome outcome = BindingService.bind(serverPlayer, armorStand, hand);
        if (!outcome.success() && outcome.failure() != BindingService.Failure.DUPLICATE) {
            serverPlayer.displayClientMessage(outcome.message().copy().withStyle(ChatFormatting.RED), true);
        }
        return outcome.success() ? InteractionResult.CONSUME : InteractionResult.FAIL;
    }
}
