package com.otectus.runic_gods.client;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.client.particle.DivineAuraParticle;
import com.otectus.runic_gods.client.particle.DivineBurstParticle;
import com.otectus.runic_gods.client.particle.DivineGlyphParticle;
import com.otectus.runic_gods.client.particle.DivineRuneParticle;
import com.otectus.runic_gods.client.render.boss.GodBossRenderer;
import com.otectus.runic_gods.registry.ModEntities;
import com.otectus.runic_gods.registry.ModParticles;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RegisterParticleProvidersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

/**
 * All client-only mod-bus setup. Lives here so RunicGodsMod never names a
 * client class — a dedicated server that loads the mod class must not resolve
 * renderers, particle providers or animation code.
 */
@Mod.EventBusSubscriber(modid = RunicGodsMod.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ClientSetup {

    private ClientSetup() {
    }

    @SubscribeEvent
    public static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModEntities.GOD_BOSS.get(), GodBossRenderer::new);
    }

    @SubscribeEvent
    public static void onRegisterParticleProviders(RegisterParticleProvidersEvent event) {
        event.registerSpriteSet(ModParticles.DIVINE_AURA.get(), DivineAuraParticle.Provider::new);
        event.registerSpriteSet(ModParticles.DIVINE_RUNE.get(), DivineRuneParticle.Provider::new);
        event.registerSpriteSet(ModParticles.DIVINE_BURST.get(), DivineBurstParticle.Provider::new);
        event.registerSpriteSet(ModParticles.DIVINE_GLYPH.get(), DivineGlyphParticle.Provider::new);
    }

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(PlayerAnimationHandler::init);
    }
}
