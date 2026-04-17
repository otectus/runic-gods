package com.otectus.runic_gods.compat;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.config.RunicGodsConfig;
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

import java.util.Optional;

/**
 * Replaces BrassAmber Battletower golems with Runic Gods god bosses.
 *
 * Listens on {@link EntityJoinLevelEvent}, identifies BABT golem entities by
 * their registry ResourceLocation (no compile dep on BABT), rolls a god based
 * on the tower type + biome, cancels the golem's spawn, and kicks off our own
 * spawn sequence in the same position.
 *
 * If BABT isn't loaded, the mod is disabled via config, or no mapping exists,
 * the event passes through unchanged.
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
        Optional<TowerType> towerOpt = TowerType.fromGolemEntityId(typeId);
        if (towerOpt.isEmpty()) return;

        ServerLevel level = (ServerLevel) event.getLevel();
        BlockPos spawnPos = entity.blockPosition();
        Holder<Biome> biome = level.getBiome(spawnPos);
        RandomSource random = level.getRandom();
        double wildcardChance = RunicGodsConfig.COMMON.babtWildcardChance.get();

        Optional<ResourceLocation> godIdOpt = BiomeGodMapper.assign(towerOpt.get(), biome, random, wildcardChance);
        if (godIdOpt.isEmpty()) {
            RunicGodsMod.LOGGER.debug("[RunicGods] BABT: no god mapped for {} at {} — leaving golem intact", typeId, spawnPos);
            return;
        }

        // Prevent the golem from ever joining the world.
        event.setCanceled(true);

        // Replace with our god boss at the same position.
        boolean spawned = GodBossSpawner.spawnForGod(level, spawnPos, godIdOpt.get());
        if (!spawned) {
            RunicGodsMod.LOGGER.debug("[RunicGods] BABT: spawn of {} at {} aborted (already assigned or missing god data)",
                    godIdOpt.get(), spawnPos);
        }
    }
}
