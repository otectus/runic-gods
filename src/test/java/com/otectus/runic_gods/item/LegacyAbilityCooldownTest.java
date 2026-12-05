package com.otectus.runic_gods.item;

import com.otectus.runic_gods.TestBootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/**
 * The bow and crossbow used to count their ability cooldown down on the stack.
 * A 0.2.0 stack must hand that remainder over exactly once and lose the tag: a
 * kept tag is dead weight, and a re-read one is a free reset.
 */
class LegacyAbilityCooldownTest {

    private static final int MAX = 240;

    @BeforeAll
    static void bootstrap() {
        TestBootstrap.ensure();
    }

    private static ItemStack legacyStack(int remainingTicks) {
        ItemStack stack = new ItemStack(Items.BOW);
        stack.getOrCreateTag().putInt("AbilityCooldownTicks", remainingTicks);
        return stack;
    }

    @Test
    void theRemainderMigratesOnceAndTheTagIsGone() {
        ItemStack stack = legacyStack(100);

        assertEquals(100, LegacyAbilityCooldown.migrate(stack, null, Items.BOW, MAX));
        assertFalse(stack.getOrCreateTag().contains("AbilityCooldownTicks"),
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
        assertFalse(stack.getOrCreateTag().contains("AbilityCooldownTicks"));
    }

    @Test
    void aStackWithoutTheTagIsLeftAlone() {
        ItemStack stack = new ItemStack(Items.BOW);

        assertEquals(0, LegacyAbilityCooldown.migrate(stack, null, Items.BOW, MAX));
    }
}
