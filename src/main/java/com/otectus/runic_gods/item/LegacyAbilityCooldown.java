package com.otectus.runic_gods.item;

import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

final class LegacyAbilityCooldown {

    private static final String LEGACY_KEY = "AbilityCooldownTicks";

    private LegacyAbilityCooldown() {
    }

    static int migrate(ItemStack stack, Entity entity, Item item, int maxCooldownTicks) {
        CustomData custom = stack.get(DataComponents.CUSTOM_DATA);
        if (custom == null || custom.isEmpty()) {
            return 0;
        }
        CompoundTag tag = custom.copyTag();
        if (!tag.contains(LEGACY_KEY)) {
            return 0;
        }

        int remaining = Mth.clamp(tag.getInt(LEGACY_KEY), 0, maxCooldownTicks);
        tag.remove(LEGACY_KEY);
        if (tag.isEmpty()) {
            stack.remove(DataComponents.CUSTOM_DATA);
        } else {
            stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        }

        if (remaining > 0 && entity instanceof Player player) {
            DivineCooldowns.start(player, stack,
                    Math.max(remaining, DivineCooldowns.remainingTicks(player, stack, maxCooldownTicks)));
        }
        return remaining;
    }
}
