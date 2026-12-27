package com.otectus.runic_gods.effect;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.apostasy.ScarEffectHandler;
import com.otectus.runic_gods.util.PersistentData;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;
import org.jetbrains.annotations.Nullable;

/** Applies blessing and scar durability modifiers to positive wear on real server players. */
@EventBusSubscriber(modid = RunicGodsMod.MODID)
public final class DurabilityDamage {
    private static final String CARRY_KEY = "runic_gods_durability_remainder";
    private DurabilityDamage() {}

    public static int apply(ItemStack stack, int amount, @Nullable ServerPlayer player) {
        if (amount <= 0) return amount;
        if (player == null || player instanceof FakePlayer || player.level().isClientSide
                || player.getAbilities().instabuild || !stack.isDamageableItem()) {
            return amount;
        }
        EffectProfile profile = EffectProfileCache.get(player);
        double blessing = profile == null ? 1 : DurabilityMath.validMultiplier(
                profile.getMultiplier(EffectType.DURABILITY_MULTIPLIER));
        double scar = DurabilityMath.validMultiplier(ScarEffectHandler.getDurabilityPenaltyMultiplier(player));
        double factor = DurabilityMath.validMultiplier(blessing * scar);
        if (factor == 1) {
            clearCarryIfPresent(player);
            return amount;
        }
        // Credit belongs to the wielder, so swapping or replacing tools cannot reset rounding.
        CompoundTag data = player.getPersistentData();
        DurabilityMath.Result scaled = DurabilityMath.scale(amount, factor, data.getDouble(CARRY_KEY));
        data.putDouble(CARRY_KEY, scaled.remainder());
        return capPositiveDamage(stack.getDamageValue(), scaled.damage());
    }

    /** Clamps positive durability wear so {@code stack.getDamageValue() + amount} never overflows {@code int}. */
    public static int capForItem(ItemStack stack, int amount) {
        return capPositiveDamage(stack.getDamageValue(), amount);
    }

    static int capPositiveDamage(int currentDamage, int scaledDamage) {
        if (scaledDamage <= 0) return 0;
        int base = Math.max(0, currentDamage);
        if (base >= Integer.MAX_VALUE) return 0;
        return (long) base + scaledDamage > Integer.MAX_VALUE ? Integer.MAX_VALUE - base : scaledDamage;
    }

    private static void clearCarryIfPresent(ServerPlayer player) {
        CompoundTag existing = PersistentData.peek(player);
        if (existing != null && existing.contains(CARRY_KEY)) {
            existing.remove(CARRY_KEY);
        }
    }

    @SubscribeEvent
    public static void onClone(PlayerEvent.Clone event) {
        CompoundTag original = PersistentData.peek(event.getOriginal());
        if (original != null && original.contains(CARRY_KEY)) {
            double carry = DurabilityMath.scale(0, 1, original.getDouble(CARRY_KEY)).remainder();
            event.getEntity().getPersistentData().putDouble(CARRY_KEY, carry);
        }
    }
}
