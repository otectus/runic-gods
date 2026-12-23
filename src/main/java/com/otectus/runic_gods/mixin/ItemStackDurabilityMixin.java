package com.otectus.runic_gods.mixin;

import com.otectus.runic_gods.effect.DurabilityDamage;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Common-side hook inside vanilla {@code ItemStack#hurt}'s positive-damage branch
 * ({@code if (pAmount > 0)}), immediately before the Unbreaking lookup.
 *
 * <p>Non-damageable stacks, zero/negative repair deltas, and hits cancelled or zeroed by
 * upstream {@code HEAD} hooks never enter this callback. When Runic Gods scales positive
 * wear down to {@code 0}, the Unbreaking loop runs zero iterations and vanilla's
 * {@code if (pAmount <= 0) return false;} exits cleanly without calling {@code setDamageValue}
 * or evaluating {@code newDamage >= maxDamage}.
 */
@Mixin(ItemStack.class)
abstract class ItemStackDurabilityMixin {
    @ModifyVariable(
            method = "hurt(ILnet/minecraft/util/RandomSource;Lnet/minecraft/server/level/ServerPlayer;)Z",
            at = @At(
                    value = "FIELD",
                    target = "Lnet/minecraft/world/item/enchantment/Enchantments;UNBREAKING:Lnet/minecraft/world/item/enchantment/Enchantment;",
                    opcode = Opcodes.GETSTATIC
            ),
            argsOnly = true,
            ordinal = 0
    )
    private int runic_gods$scaleDurability(int amount, int originalAmount, RandomSource random,
                                           @Nullable ServerPlayer player) {
        return DurabilityDamage.apply((ItemStack) (Object) this, amount, player);
    }
}
