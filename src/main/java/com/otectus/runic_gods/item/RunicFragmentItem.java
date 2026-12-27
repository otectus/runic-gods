package com.otectus.runic_gods.item;

import com.otectus.runic_gods.data.GodDefinition;
import com.otectus.runic_gods.data.RunicGodsDataManager;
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

public class RunicFragmentItem extends Item {

    public RunicFragmentItem(Properties properties) {
        super(properties.stacksTo(16).rarity(Rarity.UNCOMMON));
    }

    public static ItemStack createForGod(String godId) {
        ItemStack stack = new ItemStack(com.otectus.runic_gods.registry.ModItems.RUNIC_FRAGMENT.get());
        ItemDataUtil.setSourceGod(stack, godId);
        return stack;
    }

    @Nullable
    public static String getSourceGod(ItemStack stack) {
        return ItemDataUtil.getSourceGod(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context,
                                List<Component> tooltip, TooltipFlag flag) {
        String godId = getSourceGod(stack);
        if (godId != null) {
            ResourceLocation parsed = ResourceLocation.tryParse(godId);
            GodDefinition god = parsed != null ? RunicGodsDataManager.getGods().get(parsed) : null;
            if (god != null) {
                tooltip.add(Component.translatable("runic_gods.fragment.source", god.displayName())
                        .withStyle(ChatFormatting.GOLD));
                if (!god.divineDomain().isEmpty()) {
                    tooltip.add(Component.translatable("runic_gods.fragment.domain", god.divineDomain())
                            .withStyle(ChatFormatting.GRAY));
                }
            }
        }
        tooltip.add(Component.translatable("runic_gods.fragment.tooltip")
                .withStyle(ChatFormatting.GRAY));
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return true;
    }
}
