package com.otectus.runic_gods.client;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.client.anim.PlayerAnimatorBridge;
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
import net.minecraftforge.fml.ModList;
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
        event.registerEntityRenderer(ModEntities.DIVINE_ACOLYTE.get(),
                com.otectus.runic_gods.client.render.DivineAcolyteRenderer::new);
    }

    @SubscribeEvent
    public static void onRegisterParticleProviders(RegisterParticleProvidersEvent event) {
        event.registerSpriteSet(ModParticles.DIVINE_AURA.get(), DivineAuraParticle.Provider::new);
        event.registerSpriteSet(ModParticles.DIVINE_RUNE.get(), DivineRuneParticle.Provider::new);
        event.registerSpriteSet(ModParticles.DIVINE_BURST.get(), DivineBurstParticle.Provider::new);
        event.registerSpriteSet(ModParticles.DIVINE_GLYPH.get(), DivineGlyphParticle.Provider::new);
        event.registerSpriteSet(ModParticles.DOMAIN_MOTE.get(), DivineAuraParticle.MoteProvider::new);
    }

    /**
     * A bound rune's, sigil's or challenge token's mark (layer 1) takes its god's colour, lifted
     * a little toward white so a dark domain still reads against stone, silver or gold; the
     * mark's shape (its own model) carries the god without the colour.
     */
    @SubscribeEvent
    public static void onItemColors(net.minecraftforge.client.event.RegisterColorHandlersEvent.Item event) {
        event.register((stack, tintIndex) -> tintIndex == 1
                ? markColor(com.otectus.runic_gods.content.RuneItem.getGodId(stack).orElse(null)) : 0xFFFFFFFF,
                com.otectus.runic_gods.registry.ModItems.RUNE.get());
        event.register((stack, tintIndex) -> tintIndex == 1
                ? markColor(com.otectus.runic_gods.item.DeitySigilItem.getGodId(stack)) : 0xFFFFFFFF,
                com.otectus.runic_gods.registry.ModItems.DEITY_SIGIL.get());
        event.register((stack, tintIndex) -> tintIndex == 1
                ? markColor(com.otectus.runic_gods.item.ChallengeTokenItem.getGodId(stack)) : 0xFFFFFFFF,
                com.otectus.runic_gods.registry.ModItems.CHALLENGE_TOKEN.get());
    }

    private static int markColor(@org.jetbrains.annotations.Nullable net.minecraft.resources.ResourceLocation godId) {
        com.otectus.runic_gods.data.GodRenderData render = godId == null ? null : ClientGodDataCache.get(godId);
        com.otectus.runic_gods.data.DisplaySnapshot.GodDisplay display = godId == null ? null
                : com.otectus.runic_gods.data.DisplaySnapshot.current().god(godId);
        String domain = render != null ? render.divineDomain() : display != null ? display.divineDomain() : "";
        int rgb = com.otectus.runic_gods.util.DomainColors.getDomainColorARGB(domain) & 0xFFFFFF;
        return 0xFF000000 | com.otectus.runic_gods.util.TextPalette.composite(0xFFFFFF, rgb, 0.3);
    }

    /**
     * "Runic Gods: Classic Density", an optional built-in resource pack with the world blocks
     * drawn at vanilla's 16x16. Off unless the player turns it on in Resource Packs; the 64x64
     * originals remain the default underneath it.
     */
    @SubscribeEvent
    public static void onAddPackFinders(net.minecraftforge.event.AddPackFindersEvent event) {
        if (event.getPackType() != net.minecraft.server.packs.PackType.CLIENT_RESOURCES) return;
        java.nio.file.Path root = ModList.get().getModFileById(RunicGodsMod.MODID).getFile()
                .findResource("resourcepacks/runic_gods_classic");
        net.minecraft.server.packs.repository.Pack pack = net.minecraft.server.packs.repository.Pack.readMetaAndCreate(
                RunicGodsMod.MODID + ":classic_density", net.minecraft.network.chat.Component.translatable("runic_gods.pack.classic"),
                false, name -> new net.minecraft.server.packs.PathPackResources(name, root, true),
                net.minecraft.server.packs.PackType.CLIENT_RESOURCES, net.minecraft.server.packs.repository.Pack.Position.TOP,
                net.minecraft.server.packs.repository.PackSource.BUILT_IN);
        if (pack != null) {
            event.addRepositorySource(consumer -> consumer.accept(pack));
        }
    }

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        // The mod list's Config button opens the in-game presentation settings.
        net.minecraftforge.fml.ModLoadingContext.get().registerExtensionPoint(
                net.minecraftforge.client.ConfigScreenHandler.ConfigScreenFactory.class,
                () -> new net.minecraftforge.client.ConfigScreenHandler.ConfigScreenFactory(
                        (mc, parent) -> new com.otectus.runic_gods.client.screen.PresentationSettingsScreen(parent)));
        // The bridge type must not be named until after the presence check runs,
        // so the guard and the call both live inside the lambda body.
        event.enqueueWork(() -> {
            if (ModList.get().isLoaded("playeranimator")) {
                PlayerAnimatorBridge.init();
                com.otectus.runic_gods.compat.IntegrationRegistry.markHooked(
                        com.otectus.runic_gods.compat.IntegrationRegistry.Integration.PLAYER_ANIMATOR,
                        "prayer and ritual body animations");
            } else {
                RunicGodsMod.LOGGER.info("[RunicGods] playerAnimator not present, skipping animation init");
            }
        });
    }
}
