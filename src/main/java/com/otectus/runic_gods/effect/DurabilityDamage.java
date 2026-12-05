package com.otectus.runic_gods.effect;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.apostasy.ScarEffectHandler;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.jetbrains.annotations.Nullable;

/** Applies blessing and scar durability to vanilla and modded damageable items on the server. */
@Mod.EventBusSubscriber(modid = RunicGodsMod.MODID)
public final class DurabilityDamage {
    private static final String CARRY_KEY = "runic_gods_durability_remainder";
    private DurabilityDamage() {}

    public static int apply(ItemStack stack, int amount, @Nullable ServerPlayer player) {
        if (amount <= 0) return 0;
        if (player == null || player.level().isClientSide || player.getAbilities().instabuild
                || !stack.isDamageableItem()) return amount;
        EffectProfile profile = EffectProfileCache.get(player);
        double blessing = profile == null ? 1 : DurabilityMath.validMultiplier(
                profile.getMultiplier(EffectType.DURABILITY_MULTIPLIER));
        double scar = DurabilityMath.validMultiplier(ScarEffectHandler.getDurabilityPenaltyMultiplier(player));
        double factor = DurabilityMath.validMultiplier(blessing * scar);
        if (factor == 1) return amount;
        // Credit belongs to the wielder, so swapping or replacing tools cannot reset rounding.
        var data = player.getPersistentData();
        DurabilityMath.Result scaled = DurabilityMath.scale(amount, factor, data.getDouble(CARRY_KEY));
        data.putDouble(CARRY_KEY, scaled.remainder());
        return scaled.damage();
    }

    @SubscribeEvent
    public static void onClone(PlayerEvent.Clone event) {
        var original = com.otectus.runic_gods.util.PersistentData.peek(event.getOriginal());
        if (original != null && original.contains(CARRY_KEY)) {
            double carry = DurabilityMath.scale(0, 1, original.getDouble(CARRY_KEY)).remainder();
            event.getEntity().getPersistentData().putDouble(CARRY_KEY, carry);
        }
    }
}
