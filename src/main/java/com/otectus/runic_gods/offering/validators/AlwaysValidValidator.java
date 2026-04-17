package com.otectus.runic_gods.offering.validators;

import com.otectus.runic_gods.data.GodDefinition;
import com.otectus.runic_gods.offering.OfferingValidator;
import com.otectus.runic_gods.offering.ValidationResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

public class AlwaysValidValidator implements OfferingValidator {
    private static final float DEFAULT_VALUE = 5.0f;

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
    public String getValidatorId() {
        return "always_valid";
    }
}
