package com.otectus.runic_gods;

import com.mojang.logging.LogUtils;
import com.otectus.runic_gods.advancement.ModCriteria;
import com.otectus.runic_gods.boss.GodBossEntity;
import com.otectus.runic_gods.boss.archetype.BossArchetypes;
import com.otectus.runic_gods.command.RunicGodsCommands;
import com.otectus.runic_gods.config.RunicGodsConfig;
import com.otectus.runic_gods.data.RunicGodsDataManager;
import com.otectus.runic_gods.item.ability.DivineAbilityRegistry;
import com.otectus.runic_gods.network.ModNetwork;
import com.otectus.runic_gods.registry.ModAttachments;
import com.otectus.runic_gods.registry.ModBlockEntities;
import com.otectus.runic_gods.registry.ModBlocks;
import com.otectus.runic_gods.registry.ModConditions;
import com.otectus.runic_gods.registry.ModCreativeTabs;
import com.otectus.runic_gods.registry.ModDataComponents;
import com.otectus.runic_gods.registry.ModEffects;
import com.otectus.runic_gods.registry.ModEntities;
import com.otectus.runic_gods.registry.ModItems;
import com.otectus.runic_gods.registry.ModLootConditions;
import com.otectus.runic_gods.registry.ModMenus;
import com.otectus.runic_gods.registry.ModParticles;
import com.otectus.runic_gods.registry.ModRecipeSerializers;
import com.otectus.runic_gods.registry.ModSounds;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import org.slf4j.Logger;

@Mod(RunicGodsMod.MODID)
public class RunicGodsMod {
    public static final String MODID = "runic_gods";
    public static final Logger LOGGER = LogUtils.getLogger();

    public RunicGodsMod(IEventBus modBus, ModContainer container) {
        BossArchetypes.registerBuiltins();

        ModDataComponents.DATA_COMPONENTS.register(modBus);
        ModAttachments.ATTACHMENTS.register(modBus);
        ModConditions.CONDITION_CODECS.register(modBus);
        ModCriteria.TRIGGERS.register(modBus);
        ModBlocks.BLOCKS.register(modBus);
        ModItems.ITEMS.register(modBus);
        ModBlockEntities.BLOCK_ENTITIES.register(modBus);
        ModMenus.MENUS.register(modBus);
        ModEntities.ENTITIES.register(modBus);
        ModEffects.MOB_EFFECTS.register(modBus);
        ModCreativeTabs.CREATIVE_TABS.register(modBus);
        ModParticles.PARTICLE_TYPES.register(modBus);
        ModSounds.SOUND_EVENTS.register(modBus);
        ModLootConditions.LOOT_CONDITIONS.register(modBus);
        ModRecipeSerializers.RECIPE_SERIALIZERS.register(modBus);

        modBus.addListener(this::onCommonSetup);
        modBus.addListener(this::onEntityAttributeCreation);
        modBus.addListener(ModCreativeTabs::onBuildContents);
        modBus.addListener(ModNetwork::onRegisterPayloads);

        LOGGER.info("[RunicGods] Mod constructor complete — all registries queued");

        container.registerConfig(ModConfig.Type.COMMON, RunicGodsConfig.COMMON_SPEC, "runic_gods/runic_gods-common.toml");
        container.registerConfig(ModConfig.Type.SERVER, RunicGodsConfig.SERVER_SPEC, "runic_gods/runic_gods-server.toml");
        container.registerConfig(ModConfig.Type.CLIENT, RunicGodsConfig.CLIENT_SPEC, "runic_gods/runic_gods-client.toml");

        NeoForge.EVENT_BUS.addListener(this::onAddReloadListeners);
        NeoForge.EVENT_BUS.addListener(this::onRegisterCommands);
    }

    private void onCommonSetup(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            DivineAbilityRegistry.init();
            com.otectus.runic_gods.compat.CorpseCompat.init();
            com.otectus.runic_gods.compat.FtbTeamsCompat.init();
            com.otectus.runic_gods.compat.ImmersiveCompat.init();
            com.otectus.runic_gods.compat.ModEntityRelations.init();
            com.otectus.runic_gods.compat.mca.McaEcosystemCompat.init();
            com.otectus.runic_gods.compat.mca.TownsteadCompat.init();
            com.otectus.runic_gods.compat.ecosystem.RunicSuiteCompat.init();
            com.otectus.runic_gods.compat.ecosystem.RpgLoreCompat.init();
            com.otectus.runic_gods.compat.ecosystem.MagicEcosystemCompat.init();
            com.otectus.runic_gods.compat.ModCompatHandler.init();
            com.otectus.runic_gods.compat.BrassAmberBattletowersCompat.reportStatus();
            LOGGER.info("Runic Gods ability registry and compat handlers initialized");
        });
    }

    private void onEntityAttributeCreation(EntityAttributeCreationEvent event) {
        event.put(ModEntities.GOD_BOSS.get(), GodBossEntity.createAttributes().build());
        event.put(ModEntities.DIVINE_ACOLYTE.get(), com.otectus.runic_gods.entity.DivineAcolyteEntity.createAttributes().build());
    }

    private void onAddReloadListeners(AddReloadListenerEvent event) {
        LOGGER.info("[RunicGods] AddReloadListenerEvent fired — registering data reload listeners");
        RunicGodsDataManager.registerReloadListeners(event);
    }

    private void onRegisterCommands(RegisterCommandsEvent event) {
        LOGGER.info("[RunicGods] RegisterCommandsEvent fired — registering /runic_gods commands");
        RunicGodsCommands.register(event.getDispatcher());
    }
}
