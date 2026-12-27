package com.otectus.runic_gods.compat;

import net.minecraft.core.registries.BuiltInRegistries;

import com.otectus.runic_gods.RunicGodsMod;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Isolated compatibility class for SimplySwords.
 * This class is ONLY referenced when ModCompatHandler.SIMPLY_SWORDS_LOADED is true.
 */
public class SimplySwordsCompat {

    /**
     * Resolve a SimplySwords weapon by registry name.
     *
     * @param weaponId the full registry name (e.g., "simplyswords:longsword")
     * @return the weapon ItemStack, or empty if not found
     */
    public static ItemStack getWeapon(String weaponId) {
        try {
            ResourceLocation rl = ResourceLocation.parse(weaponId);
            Item item = BuiltInRegistries.ITEM.get(rl);
            if (item != null && item != Items.AIR) {
                return new ItemStack(item);
            }
            RunicGodsMod.LOGGER.warn("SimplySwords weapon not found in registry: {}", weaponId);
        } catch (Exception e) {
            RunicGodsMod.LOGGER.warn("Failed to resolve SimplySwords weapon '{}': {}", weaponId, e.getMessage());
        }
        return ItemStack.EMPTY;
    }
}
