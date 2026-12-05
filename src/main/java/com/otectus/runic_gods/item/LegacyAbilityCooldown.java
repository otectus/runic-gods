package com.otectus.runic_gods.item;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * One-shot migration off the 0.2.0 {@code AbilityCooldownTicks} stack tag.
 *
 * The divine bow and crossbow counted their ability cooldown down themselves on
 * the stack while the seven melee weapons used vanilla {@link net.minecraft.world.item.ItemCooldowns}.
 * They now use persisted deadlines, so a stack carrying the old tag hands
 * its remaining duration over once - clamped to the ability's own maximum, since
 * a hand-edited tag must not buy a longer or a shorter cooldown - and loses the
 * key. A 0.2.0 bow in a chest neither keeps a dead tag nor gains a free reset.
 */
final class LegacyAbilityCooldown {

    private static final String LEGACY_KEY = "AbilityCooldownTicks";

    private LegacyAbilityCooldown() {
    }

    /** Returns the duration handed over, in ticks; zero when there was nothing to migrate. */
    static int migrate(ItemStack stack, Entity entity, Item item, int maxCooldownTicks) {
        if (!stack.hasTag()) {
            return 0;
        }
        CompoundTag tag = stack.getTag();
        if (!tag.contains(LEGACY_KEY)) {
            return 0;
        }

        int remaining = Mth.clamp(tag.getInt(LEGACY_KEY), 0, maxCooldownTicks);
        tag.remove(LEGACY_KEY);

        if (remaining > 0 && entity instanceof Player player) {
            // A separate vanilla cooldown must not discard the persisted ability deadline.
            DivineCooldowns.start(player, stack,
                    Math.max(remaining, DivineCooldowns.remainingTicks(player, stack, maxCooldownTicks)));
        }
        return remaining;
    }
}
