package com.otectus.runic_gods.mixin;

import com.otectus.runic_gods.effect.DurabilityDamage;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Common-side hook; ItemStack.hurtAndBreak delegates here after Forge's item-specific damage hook. */
@Mixin(ItemStack.class)
abstract class ItemStackDurabilityMixin {
    @ModifyVariable(method = "hurt(ILnet/minecraft/util/RandomSource;Lnet/minecraft/server/level/ServerPlayer;)Z",
            at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private int runic_gods$scaleDurability(int amount, int originalAmount, RandomSource random,
                                         @Nullable ServerPlayer player) {
        return DurabilityDamage.apply((ItemStack) (Object) this, amount, player);
    }
}
