package com.otectus.runic_gods.compat;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.boss.BossSpawnAnimationHandler;
import com.otectus.runic_gods.config.RunicGodsConfig;
import com.otectus.runic_gods.data.GodDefinition;
import com.otectus.runic_gods.data.RunicGodsDataManager;
import com.otectus.runic_gods.worldstate.GodWorldState;
import com.otectus.runic_gods.worldstate.TowerAssignment;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraftforge.common.MinecraftForge;

import java.util.Optional;
import java.util.UUID;

/**
 * Spawns a god boss at a former golem position and, only if the entity really
 * joined the level, persists the god-to-tower assignment.
 *
 * The assignment record is built up front but never stored until the spawn
 * succeeds, so a failed replacement leaves the world state untouched.
 */
public final class GodBossSpawner {
    private GodBossSpawner() {}

    /** Vertical padding above/below the golem-spawn position for the leash AABB. */
    private static final int ARENA_Y_PAD_ABOVE = 24;
    private static final int ARENA_Y_PAD_BELOW = 8;

    /**
     * Try to claim this tower for the given god and spawn its boss.
     * Only {@link BossSpawnResult#SPAWNED} mutates persistent state.
     */
    public static BossSpawnResult trySpawnForGod(ServerLevel level, BlockPos towerPos,
                                                 ResourceLocation godId, TowerType towerType) {
        if (!RunicGodsConfig.COMMON.bossesEnabled.get()) {
            return BossSpawnResult.DISABLED;
        }

        GodDefinition god = RunicGodsDataManager.getGods().get(godId);
        if (god == null) {
            RunicGodsMod.LOGGER.warn("[RunicGods] BABT: no god definition for {} — skipping spawn", godId);
            return BossSpawnResult.UNKNOWN_GOD;
        }

        GodWorldState state = GodWorldState.get(level.getServer());
        String godIdKey = godId.toString();

        String dim = level.dimension().location().toString();
        var existing = state.getArena(TowerAssignment.towerArenaId(dim, towerPos));
        if (existing.isPresent()) {
            // This tower already is an arena: its own lifecycle decides when the avatar returns.
            return BossSpawnResult.GOD_ALREADY_ASSIGNED;
        }
        int cap = RunicGodsConfig.COMMON.maxArenasPerGod.get();
        if (cap > 0 && state.towerArenaCount(godIdKey) >= cap) {
            // The configured number of towers already belongs to this god; leave this one alone.
            return BossSpawnResult.GOD_ALREADY_ASSIGNED;
        }

        int r = Math.max(8, (int) god.boss().leashRadius());
        BoundingBox bounds = new BoundingBox(
                towerPos.getX() - r, towerPos.getY() - ARENA_Y_PAD_BELOW, towerPos.getZ() - r,
                towerPos.getX() + r, towerPos.getY() + ARENA_Y_PAD_ABOVE, towerPos.getZ() + r
        );
        TowerAssignment record = TowerAssignment.pending(godIdKey, towerPos, bounds, dim);

        Optional<UUID> bossUUID = BossSpawnAnimationHandler.beginSpawnSequence(level, record);
        if (bossUUID.isEmpty()) {
            return BossSpawnResult.ENTITY_ADD_FAILED;
        }

        // The boss exists — now, and only now, commit the assignment.
        state.putArena(record.markAlive(bossUUID.get()));
        RunicGodsMod.LOGGER.info("[RunicGods] BABT: spawned {} for {} tower at {} in {}",
                godIdKey, towerType, towerPos, dim);
        MinecraftForge.EVENT_BUS.post(new RunicGodsEvents.BossSpawnedEvent(godIdKey, towerPos));
        return BossSpawnResult.SPAWNED;
    }
}
