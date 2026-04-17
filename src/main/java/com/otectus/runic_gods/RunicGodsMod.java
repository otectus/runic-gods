package com.otectus.runic_gods;

import com.otectus.runic_gods.boss.GodBossEntity;
import com.otectus.runic_gods.boss.GodBossRenderer;
import com.otectus.runic_gods.command.RunicGodsCommands;
import com.otectus.runic_gods.config.RunicGodsConfig;
import com.otectus.runic_gods.config.ShrineConfig;
import com.otectus.runic_gods.data.RunicGodsDataManager;
import com.otectus.runic_gods.item.ability.DivineAbilityRegistry;
import com.otectus.runic_gods.network.ModNetwork;
import com.otectus.runic_gods.structure.SchematicLoader;
import com.otectus.runic_gods.registry.ModBlockEntities;
import com.otectus.runic_gods.registry.ModBlocks;
import com.otectus.runic_gods.registry.ModEntities;
import com.otectus.runic_gods.registry.ModItems;
import com.otectus.runic_gods.registry.ModMenus;
import com.otectus.runic_gods.registry.ModStructurePieces;
import com.otectus.runic_gods.registry.ModCreativeTabs;
import com.otectus.runic_gods.registry.ModParticles;
import com.otectus.runic_gods.registry.ModStructures;
import com.mojang.logging.LogUtils;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.event.server.ServerStartingEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLPaths;
import org.slf4j.Logger;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;

@Mod(RunicGodsMod.MODID)
public class RunicGodsMod {
    public static final String MODID = "runic_gods";
    public static final Logger LOGGER = LogUtils.getLogger();

    public RunicGodsMod() {
        // Initialize GeckoLib (required for entity animation/rendering in GeckoLib 4.x)
        software.bernie.geckolib.GeckoLib.initialize();

        var modBus = FMLJavaModLoadingContext.get().getModEventBus();
        ModBlocks.BLOCKS.register(modBus);
        ModItems.ITEMS.register(modBus);
        ModBlockEntities.BLOCK_ENTITIES.register(modBus);
        ModMenus.MENUS.register(modBus);
        ModEntities.ENTITIES.register(modBus);
        ModStructures.STRUCTURE_TYPES.register(modBus);
        ModStructurePieces.STRUCTURE_PIECES.register(modBus);
        ModCreativeTabs.CREATIVE_TABS.register(modBus);
        ModParticles.PARTICLE_TYPES.register(modBus);

        modBus.addListener(this::onCommonSetup);
        modBus.addListener(this::onClientSetup);
        modBus.addListener(this::onEntityAttributeCreation);
        modBus.addListener(this::onRegisterParticleProviders);
        modBus.addListener(ModCreativeTabs::onBuildContents);

        LOGGER.info("[RunicGods] Mod constructor complete — all registries queued");

        ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, RunicGodsConfig.COMMON_SPEC, "runic_gods/runic_gods-common.toml");
        ModLoadingContext.get().registerConfig(ModConfig.Type.SERVER, RunicGodsConfig.SERVER_SPEC, "runic_gods/runic_gods-server.toml");
        ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, ShrineConfig.SPEC, "runic_gods/shrines.toml");

        // Ensure the schematics directory exists
        Path schematicsDir = FMLPaths.CONFIGDIR.get().resolve("runic_gods/schematics");
        try {
            Files.createDirectories(schematicsDir);
        } catch (IOException e) {
            LOGGER.warn("[RunicGods] Failed to create schematics directory: {}", e.getMessage());
        }

        // Migrate schematics from legacy "spells_n_gods" folder if it exists
        Path oldSchematicsDir = FMLPaths.CONFIGDIR.get().resolve("spells_n_gods/schematics");
        if (Files.isDirectory(oldSchematicsDir)) {
            LOGGER.info("[RunicGods] Found legacy schematics directory at '{}', migrating to '{}'",
                    oldSchematicsDir, schematicsDir);
            try (DirectoryStream<Path> stream = Files.newDirectoryStream(oldSchematicsDir, "*.nbt")) {
                int migrated = 0;
                for (Path source : stream) {
                    Path target = schematicsDir.resolve(source.getFileName());
                    if (!Files.exists(target)) {
                        Files.copy(source, target);
                        migrated++;
                        LOGGER.info("[RunicGods] Migrated schematic: {}", source.getFileName());
                    } else {
                        LOGGER.debug("[RunicGods] Skipping '{}' — already exists at destination", source.getFileName());
                    }
                }
                LOGGER.info("[RunicGods] Migration complete: {} file(s) copied", migrated);
            } catch (IOException e) {
                LOGGER.warn("[RunicGods] Failed to migrate legacy schematics: {}", e.getMessage());
            }
        }

        MinecraftForge.EVENT_BUS.addListener(this::onAddReloadListeners);
        MinecraftForge.EVENT_BUS.addListener(this::onRegisterCommands);
        MinecraftForge.EVENT_BUS.addListener(this::onServerStarting);
        MinecraftForge.EVENT_BUS.addListener(this::onServerStopping);
    }

    private void onCommonSetup(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            ModNetwork.register();
            DivineAbilityRegistry.init();
            com.otectus.runic_gods.compat.ModCompatHandler.init();
            com.otectus.runic_gods.compat.gods.GodCompatRegistry.registerAll();
            LOGGER.info("Runic Gods network, ability registry, and compat handlers initialized");
        });
    }

    private void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            EntityRenderers.register(ModEntities.GOD_BOSS.get(), GodBossRenderer::new);
            com.otectus.runic_gods.client.PlayerAnimationHandler.init();
        });
    }

    private void onRegisterParticleProviders(net.minecraftforge.client.event.RegisterParticleProvidersEvent event) {
        event.registerSpriteSet(ModParticles.DIVINE_AURA.get(),
                com.otectus.runic_gods.client.particle.DivineAuraParticle.Provider::new);
        event.registerSpriteSet(ModParticles.DIVINE_RUNE.get(),
                com.otectus.runic_gods.client.particle.DivineRuneParticle.Provider::new);
        event.registerSpriteSet(ModParticles.DIVINE_BURST.get(),
                com.otectus.runic_gods.client.particle.DivineBurstParticle.Provider::new);
    }

    private void onEntityAttributeCreation(EntityAttributeCreationEvent event) {
        event.put(ModEntities.GOD_BOSS.get(), GodBossEntity.createAttributes().build());
    }

    private void onAddReloadListeners(AddReloadListenerEvent event) {
        LOGGER.info("[RunicGods] AddReloadListenerEvent fired — registering data reload listeners");
        RunicGodsDataManager.registerReloadListeners(event);
    }

    private void onRegisterCommands(RegisterCommandsEvent event) {
        LOGGER.info("[RunicGods] RegisterCommandsEvent fired — registering /runicgods commands");
        RunicGodsCommands.register(event.getDispatcher());
    }

    private void onServerStarting(ServerStartingEvent event) {
        SchematicLoader.init(event.getServer());
    }

    private void onServerStopping(ServerStoppingEvent event) {
        SchematicLoader.clear();
    }
}
