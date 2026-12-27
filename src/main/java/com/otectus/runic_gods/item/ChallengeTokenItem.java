package com.otectus.runic_gods.item;

import com.otectus.runic_gods.data.DisplayNames;
import com.otectus.runic_gods.util.ItemDataUtil;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public class ChallengeTokenItem extends Item {

    public static final String TAG_GOD_ID = "GodId";

    public ChallengeTokenItem(Properties properties) {
        super(properties.stacksTo(16).rarity(Rarity.RARE));
    }

    public static ItemStack createForGod(ResourceLocation godId) {
        ItemStack stack = new ItemStack(com.otectus.runic_gods.registry.ModItems.CHALLENGE_TOKEN.get());
        ItemDataUtil.setGodIdRaw(stack, godId.toString());
        return stack;
    }

    @Nullable
    public static ResourceLocation getGodId(ItemStack stack) {
        String raw = ItemDataUtil.getGodIdRaw(stack);
        return raw != null ? ResourceLocation.tryParse(raw) : null;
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
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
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
