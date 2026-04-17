package com.otectus.runic_gods.compat.gods;

import com.otectus.runic_gods.capability.DivineTier;
import com.otectus.runic_gods.compat.ModCompatHandler;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

/**
 * Mortyss (Death) compat: death recovery with Gravestone, Corpse mods.
 * Grants brief protective buffs on respawn.
 */
public class MortyssCompatHandler extends GodCompatHandler {

    public MortyssCompatHandler() {
        super("mortyss", "Mortyss");
    }

    @Override
    public void register() {
        MinecraftForge.EVENT_BUS.register(this);
        if (ModCompatHandler.GRAVESTONE_LOADED) logInit("Gravestone death recovery");
        if (ModCompatHandler.CORPSE_LOADED) logInit("Corpse death recovery");
    }

    @SubscribeEvent
    public void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (!isActiveFollowerAtTier(player, DivineTier.DEVOUT)) return;

        // Mortyss followers get a brief grace period after respawn
        player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 200, 1, false, true, true));
        player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 200, 1, false, true, true));
        player.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 200, 0, false, true, true));
    }
}
