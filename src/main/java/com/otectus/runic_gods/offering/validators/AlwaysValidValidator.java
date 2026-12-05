package com.otectus.runic_gods.offering.validators;

import com.otectus.runic_gods.data.GodDefinition;
import com.otectus.runic_gods.offering.OfferingValidator;
import com.otectus.runic_gods.offering.ValidationResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * Accepts any non-empty stack at a flat value per unit. Exists only for packs
 * that name it explicitly; nothing ever falls back to it.
 */
public class AlwaysValidValidator implements OfferingValidator {
    /** Per unit, on the same scale as the built-in item rules (0.4 to 1.5). */
    private static final float DEFAULT_VALUE = 1.0f;

    @Override
    public ValidationResult validate(ItemStack stack, Player player, GodDefinition god) {
        if (stack.isEmpty()) {
            return ValidationResult.fail("runic_gods.offering.empty");
        }
        return ValidationResult.ok();
    }

    @Override
    public float computeValue(ItemStack stack, Player player, GodDefinition god) {
        return DEFAULT_VALUE * stack.getCount();
    }

    @Override
    public boolean matchesItem(ItemStack stack) {
        return !stack.isEmpty();
    }

    @Override
    public String getValidatorId() {
        return "always_valid";
    }
}
