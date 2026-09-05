package com.otectus.runic_gods.compat;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.config.RunicGodsConfig;
import com.otectus.runic_gods.data.GodDefinition;
import com.otectus.runic_gods.data.RunicGodsDataManager;
import com.otectus.runic_gods.worldstate.GodWorldState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.biome.Biome;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Replaces BrassAmber Battletower golems with Runic Gods god bosses.
 *
 * Listens on {@link EntityJoinLevelEvent}, identifies BABT golem entities by
 * their registry ResourceLocation (no compile dep on BABT), rolls a god from
 * the still-unassigned gods, and spawns our boss in the golem's place.
 *
 * The golem is only cancelled once the boss has actually joined the level, so
 * a failed replacement leaves the tower with its original guardian.
 */
@Mod.EventBusSubscriber(modid = RunicGodsMod.MODID)
public final class BrassAmberBattletowersCompat {
    private BrassAmberBattletowersCompat() {}

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onEntityJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide()) return;
        if (!RunicGodsConfig.COMMON.babtIntegrationEnabled.get()) return;
        if (!ModList.get().isLoaded(TowerType.BABT_MODID)) return;

        Entity entity = event.getEntity();
        ResourceLocation typeId = ForgeRegistries.ENTITY_TYPES.getKey(entity.getType());
        if (TowerType.fromGolemEntityId(typeId).isEmpty()) return;

        ServerLevel level = (ServerLevel) event.getLevel();
        BlockPos spawnPos = entity.blockPosition();
        BossSpawnResult result = handleGolemJoin(level, spawnPos, typeId, level.getBiome(spawnPos));

        if (result == BossSpawnResult.SPAWNED) {
            // The boss is in the world; the golem must never join.
            event.setCanceled(true);
            return;
        }

        log("BABT: golem {} at {} left intact ({})", typeId, spawnPos, result);
    }

    /**
     * Pure entry point for the replacement decision: resolves the tower type,
     * rolls a god from the gods that don't own a tower yet, and spawns it.
     * Never touches the golem entity, so it can be driven directly by tests.
     */
    public static BossSpawnResult handleGolemJoin(ServerLevel level, BlockPos pos,
                                                  ResourceLocation golemTypeId, Holder<Biome> biome) {
        Optional<TowerType> towerOpt = TowerType.fromGolemEntityId(golemTypeId);
        if (towerOpt.isEmpty()) return BossSpawnResult.NO_ELIGIBLE_GOD;
        TowerType tower = towerOpt.get();

        GodWorldState state = GodWorldState.get(level.getServer());
        List<GodDefinition> candidates = new ArrayList<>();
        for (GodDefinition god : RunicGodsDataManager.getGods().values()) {
            if (!state.isGodAssigned(god.id().toString())) candidates.add(god);
        }
        if (candidates.isEmpty()) return BossSpawnResult.NO_ELIGIBLE_GOD;

        RandomSource random = level.getRandom();
        double wildcardChance = RunicGodsConfig.COMMON.babtWildcardChance.get();
        Optional<ResourceLocation> godIdOpt =
                BiomeGodMapper.assign(tower, biome, random, wildcardChance, candidates);
        if (godIdOpt.isEmpty()) return BossSpawnResult.NO_ELIGIBLE_GOD;

        return GodBossSpawner.trySpawnForGod(level, pos, godIdOpt.get(), tower);
    }

    /** Debug-level unless the boss-spawning debug flag is on, in which case info. */
    private static void log(String message, Object... args) {
        if (RunicGodsConfig.COMMON.debugBossSpawning.get()) {
            RunicGodsMod.LOGGER.info("[RunicGods] " + message, args);
        } else {
            RunicGodsMod.LOGGER.debug("[RunicGods] " + message, args);
        }
    }
}
