package com.otectus.runic_gods.compat.gods;

import com.otectus.runic_gods.capability.DivineTier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

/**
 * Chronyx (Time) compat: causality edge -- reactive speed buff after taking damage.
 */
public class ChronyxCompatHandler extends GodCompatHandler {

    public ChronyxCompatHandler() {
        super("chronyx", "Chronyx");
    }

    @Override
    public void register() {
        MinecraftForge.EVENT_BUS.register(this);
        logInit("Causality Edge reactive buff");
    }

    @SubscribeEvent
    public void onPlayerHurt(LivingHurtEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (!isActiveFollowerAtTier(player, DivineTier.EXALTED)) return;

        // Causality Edge: after taking damage, gain brief Speed + Haste burst
        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 60, 1, false, false, true));
        player.addEffect(new MobEffectInstance(MobEffects.DIG_SPEED, 60, 1, false, false, true));
    }
}
