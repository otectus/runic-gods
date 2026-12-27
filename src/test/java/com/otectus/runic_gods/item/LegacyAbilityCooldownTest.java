package com.otectus.runic_gods.item;

import com.otectus.runic_gods.TestBootstrap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class LegacyAbilityCooldownTest {

    private static final int MAX = 240;

    @BeforeAll
    static void bootstrap() {
        TestBootstrap.ensure();
    }

    private static ItemStack legacyStack(int remainingTicks) {
        ItemStack stack = new ItemStack(Items.BOW);
        CompoundTag tag = new CompoundTag();
        tag.putInt("AbilityCooldownTicks", remainingTicks);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        return stack;
    }

    private static boolean hasLegacyKey(ItemStack stack) {
        CustomData custom = stack.get(DataComponents.CUSTOM_DATA);
        return custom != null && custom.copyTag().contains("AbilityCooldownTicks");
    }

    @Test
    void theRemainderMigratesOnceAndTheTagIsGone() {
        ItemStack stack = legacyStack(100);

        assertEquals(100, LegacyAbilityCooldown.migrate(stack, null, Items.BOW, MAX));
        assertFalse(hasLegacyKey(stack),
                "the legacy cooldown tag survived the migration");
        assertEquals(0, LegacyAbilityCooldown.migrate(stack, null, Items.BOW, MAX),
                "the migration ran a second time");
    }

    @Test
    void anOversizedTagIsClampedToTheAbilityMaximum() {
        ItemStack stack = legacyStack(99_999);

        assertEquals(MAX, LegacyAbilityCooldown.migrate(stack, null, Items.BOW, MAX));
    }

    @Test
    void aNegativeTagMigratesToNothing() {
        ItemStack stack = legacyStack(-500);

        assertEquals(0, LegacyAbilityCooldown.migrate(stack, null, Items.BOW, MAX));
        assertFalse(hasLegacyKey(stack));
    }

    @Test
    void aStackWithoutTheTagIsLeftAlone() {
        ItemStack stack = new ItemStack(Items.BOW);

        assertEquals(0, LegacyAbilityCooldown.migrate(stack, null, Items.BOW, MAX));
    }
}
