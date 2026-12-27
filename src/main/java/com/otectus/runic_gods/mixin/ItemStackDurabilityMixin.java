package com.otectus.runic_gods.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.otectus.runic_gods.effect.DurabilityDamage;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.function.Consumer;

/**
 * Common-side hook inside vanilla 1.21.1 {@code ItemStack#hurtAndBreak}'s positive-damage branch
 * ({@code if (amount > 0)}), wrapping {@code EnchantmentHelper.processDurabilityChange}.
 *
 * <p>Negative repair amounts never enter the positive branch. When Runic Gods scales positive
 * wear down to {@code 0}, returning {@code 0} lets vanilla's {@code if (amount <= 0) return;}
 * exit cleanly without calling {@code setDamageValue} or breaking a max-damage stack. Positive
 * scaled wear passes through {@code processDurabilityChange} so Unbreaking stacks afterward.
 */
@Mixin(ItemStack.class)
abstract class ItemStackDurabilityMixin {
    @WrapOperation(
            method = "hurtAndBreak(ILnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/LivingEntity;Ljava/util/function/Consumer;)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/item/enchantment/EnchantmentHelper;processDurabilityChange(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/item/ItemStack;I)I"
            )
    )
    private int runic_gods$scaleDurability(ServerLevel level, ItemStack stack, int amount, Operation<Integer> original,
                                           int originalAmount, ServerLevel methodLevel, @Nullable LivingEntity entity,
                                           Consumer<Item> onBreak) {
        ServerPlayer player = entity instanceof ServerPlayer sp ? sp : null;
        int scaled = DurabilityDamage.apply(stack, amount, player);
        if (scaled <= 0) {
            return 0;
        }
        int processed = original.call(level, stack, scaled);
        return processed <= 0 ? processed : DurabilityDamage.capForItem(stack, processed);
    }
}
