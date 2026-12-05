package com.otectus.runic_gods.content;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.binding.BindingService;
import com.otectus.runic_gods.data.GodDefinition;
import com.otectus.runic_gods.data.RunicGodsDataManager;
import com.otectus.runic_gods.registry.ModItems;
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
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Optional;

public class RuneItem extends Item {
    public static final String TAG_GOD_ID = "GodId";

    public RuneItem(Properties properties) {
        super(properties);
    }

    public static Optional<ResourceLocation> getGodId(ItemStack stack) {
        if (stack.hasTag() && stack.getTag().contains(TAG_GOD_ID)) {
            String id = stack.getTag().getString(TAG_GOD_ID);
            // Called while a tooltip renders; malformed NBT must never throw here.
            return RunicIds.tryResolve(id, RunicGodsMod.MODID);
        }
        return Optional.empty();
    }

    /** Whether the stack carries the tag at all, however malformed its value. */
    public static boolean hasGodIdTag(ItemStack stack) {
        return stack.hasTag() && stack.getTag().contains(TAG_GOD_ID);
    }

    /** The raw tag value, for reporting an id that does not parse. */
    public static String rawGodId(ItemStack stack) {
        return hasGodIdTag(stack) ? stack.getTag().getString(TAG_GOD_ID) : "";
    }

    public static void setGodId(ItemStack stack, ResourceLocation godId) {
        stack.getOrCreateTag().putString(TAG_GOD_ID, godId.toString());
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
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, level, tooltip, flag);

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
            // Four distinct states: bound above, then a well-formed id with no
            // definition, an id that does not parse at all, and no tag at all.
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

        // Show scar history if player has scars (client-only lookup of the local player)
        if (level != null && level.isClientSide()) {
            net.minecraftforge.fml.DistExecutor.unsafeRunWhenOn(net.minecraftforge.api.distmarker.Dist.CLIENT,
                    () -> () -> com.otectus.runic_gods.client.RuneTooltipClient.appendScarHistory(tooltip));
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

    /**
     * The plain-interact route. A vanilla client reaches an armor stand through
     * the precise-hit event instead (see {@code RuneBindingInteractionHandler});
     * both land in the same transaction, whose guard ignores the second of a
     * doubled click.
     */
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
