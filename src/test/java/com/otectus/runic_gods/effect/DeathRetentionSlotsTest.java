package com.otectus.runic_gods.effect;

import com.otectus.runic_gods.TestBootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies {@code keep_hotbar} and {@code keep_armor} stack-identity retention
 * rules alongside Curse of Vanishing exclusion and probabilistic fallback.
 */
class DeathRetentionSlotsTest {

    static {
        TestBootstrap.ensure();
    }

    @Test
    void guaranteedSlotStackIsRetainedEvenWhenChanceIsZero() {
        ItemStack hotbarSword = new ItemStack(Items.DIAMOND_SWORD);
        ItemStack inventorySword = new ItemStack(Items.DIAMOND_SWORD);
        Set<ItemStack> guaranteed = Collections.newSetFromMap(new IdentityHashMap<>());
        guaranteed.add(hotbarSword);

        assertTrue(DeathRetention.shouldRetainDrop(hotbarSword, guaranteed, 0f, 0.99f));
        assertFalse(DeathRetention.shouldRetainDrop(inventorySword, guaranteed, 0f, 0.99f),
                "identical stack instance not in hotbar/armor must use ordinary chance");
    }

    @Test
    void vanishingCurseAndEmptyStacksAreNeverRetained() {
        ItemStack cursed = new ItemStack(Items.NETHERITE_HELMET);
        net.minecraft.world.item.enchantment.Enchantment vanishing =
                net.minecraft.world.item.enchantment.Enchantment.enchantment(
                        net.minecraft.world.item.enchantment.Enchantment.definition(
                                net.minecraft.core.HolderSet.empty(), 1, 1,
                                net.minecraft.world.item.enchantment.Enchantment.constantCost(25),
                                net.minecraft.world.item.enchantment.Enchantment.constantCost(50),
                                8, net.minecraft.world.entity.EquipmentSlotGroup.ANY))
                        .withEffect(net.minecraft.world.item.enchantment.EnchantmentEffectComponents.PREVENT_EQUIPMENT_DROP)
                        .build(net.minecraft.resources.ResourceLocation.withDefaultNamespace("vanishing_curse"));
        cursed.enchant(net.minecraft.core.Holder.direct(vanishing), 1);
        Set<ItemStack> guaranteed = Collections.newSetFromMap(new IdentityHashMap<>());
        guaranteed.add(cursed);

        assertFalse(DeathRetention.shouldRetainDrop(cursed, guaranteed, 1.0f, 0.0f));
        assertFalse(DeathRetention.shouldRetainDrop(ItemStack.EMPTY, guaranteed, 1.0f, 0.0f));
    }

    @Test
    void chanceFallbackRetainsNonGuaranteedStacksWithinRoll() {
        ItemStack stack = new ItemStack(Items.IRON_INGOT);
        assertTrue(DeathRetention.shouldRetainDrop(stack, null, 0.5f, 0.2f));
        assertFalse(DeathRetention.shouldRetainDrop(stack, null, 0.5f, 0.8f));
    }
}
