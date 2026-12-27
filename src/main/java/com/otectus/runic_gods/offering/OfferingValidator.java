package com.otectus.runic_gods.offering;

import net.minecraft.core.registries.BuiltInRegistries;

import com.otectus.runic_gods.capability.EvidenceLedger;
import com.otectus.runic_gods.data.GodDefinition;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.Set;

public interface OfferingValidator {

    /** The diminishing factor a validator uses when it declares none. */
    double DEFAULT_DIMINISHING_FACTOR = 0.8;
    /** The smallest unit value worth consuming an item for, when a validator declares none. */
    double DEFAULT_MINIMUM_UNIT_VALUE = 0.05;

    ValidationResult validate(ItemStack stack, Player player, GodDefinition god);

    float computeValue(ItemStack stack, Player player, GodDefinition god);

    /**
     * What one unit of this stack is worth before diminishing returns. Offerings
     * are priced per unit so a stack is worth exactly the sum of its units.
     */
    default float unitValue(ItemStack stack, Player player, GodDefinition god) {
        return computeValue(stack.copyWithCount(1), player, god);
    }

    /**
     * The ledger category repeated offerings of this stack share. Cheap variants
     * of one thing should share a category so swapping between them cannot reset
     * diminishing returns.
     */
    default String categoryOf(ItemStack stack) {
        var key = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return "item:" + (key == null ? "unknown" : key);
    }

    /** Evidence one accepted unit spends; empty when the rule asks for none. */
    default Set<EvidenceLedger.Kind> evidenceKinds() {
        return Set.of();
    }

    /** Each further unit of a category is worth this fraction of the previous one. */
    default double diminishingFactor() {
        return DEFAULT_DIMINISHING_FACTOR;
    }

    /** A unit worth less than this is refused rather than consumed for nothing. */
    default double minimumUnitValue() {
        return DEFAULT_MINIMUM_UNIT_VALUE;
    }

    /**
     * Whether the item itself is the kind this validator accepts, ignoring every
     * check that needs a player or evidence. Used to classify a held stack, never
     * to authorize an offering.
     */
    default boolean matchesItem(ItemStack stack) {
        return false;
    }

    default String getValidatorId() {
        return "unknown";
    }
}
