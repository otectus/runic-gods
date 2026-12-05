package com.otectus.runic_gods.offering.validators;

import com.otectus.runic_gods.data.GodDefinition;
import com.otectus.runic_gods.offering.OfferingValidator;
import com.otectus.runic_gods.offering.ValidationResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * The fallback when a god names a validator that does not exist. Offerings are a
 * favor faucet, so an unresolved validator must reject rather than accept —
 * a broken datapack should stall worship, not hand out unlimited favor.
 */
public class DenyAllValidator implements OfferingValidator {

    @Override
    public ValidationResult validate(ItemStack stack, Player player, GodDefinition god) {
        return ValidationResult.fail("runic_gods.offering.validator_unavailable");
    }

    @Override
    public float computeValue(ItemStack stack, Player player, GodDefinition god) {
        return 0f;
    }

    @Override
    public String getValidatorId() {
        return "deny_all";
    }
}
