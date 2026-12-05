package com.otectus.runic_gods.item;

import com.otectus.runic_gods.data.DisplayNames;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * A challenge token: the vanilla-crafted invitation that opens a god's first
 * avatar challenge at a matching monument, with no boss drop and no optional
 * structure mod required. One item type serves every god, built-in or
 * datapack, through its {@code GodId} tag.
 *
 * The lore split is deliberate: a bound rune establishes worship, a deity sigil
 * proves a victory and calls a rematch, and a challenge token opens the first
 * challenge.
 */
public class ChallengeTokenItem extends Item {

    public static final String TAG_GOD_ID = "GodId";

    public ChallengeTokenItem(Properties properties) {
        super(properties.stacksTo(16).rarity(Rarity.RARE));
    }

    public static ItemStack createForGod(ResourceLocation godId) {
        ItemStack stack = new ItemStack(com.otectus.runic_gods.registry.ModItems.CHALLENGE_TOKEN.get());
        stack.getOrCreateTag().putString(TAG_GOD_ID, godId.toString());
        return stack;
    }

    @Nullable
    public static ResourceLocation getGodId(ItemStack stack) {
        if (stack.hasTag() && stack.getTag().contains(TAG_GOD_ID)) {
            return ResourceLocation.tryParse(stack.getTag().getString(TAG_GOD_ID));
        }
        return null;
    }

    @Override
    public Component getName(ItemStack stack) {
        ResourceLocation godId = getGodId(stack);
        if (godId == null) {
            return super.getName(stack);
        }
        return Component.translatable("item.runic_gods.challenge_token.bound", DisplayNames.god(godId));
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        ResourceLocation godId = getGodId(stack);
        if (godId == null) {
            tooltip.add(Component.translatable("item.runic_gods.challenge_token.unbound")
                    .withStyle(ChatFormatting.RED));
        }
        tooltip.add(Component.translatable("item.runic_gods.challenge_token.tooltip")
                .withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("item.runic_gods.challenge_token.tooltip2")
                .withStyle(ChatFormatting.GRAY));
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return getGodId(stack) != null;
    }
}
