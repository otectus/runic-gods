package com.otectus.runic_gods.compat;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.boss.BossSpawnAnimationHandler;
import com.otectus.runic_gods.data.GodDefinition;
import com.otectus.runic_gods.data.RunicGodsDataManager;
import com.otectus.runic_gods.worldstate.GodWorldState;
import com.otectus.runic_gods.worldstate.TowerAssignment;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/**
 * Helper that registers a god-to-tower assignment and kicks off the dramatic
 * spawn animation for a god boss at the former golem position.
 *
 * Assumes the caller has already validated that the god definition exists and
 * that this tower position isn't already occupied.
 */
public final class GodBossSpawner {
    private GodBossSpawner() {}

    /** Vertical padding above/below the golem-spawn position for the leash AABB. */
    private static final int ARENA_Y_PAD_ABOVE = 24;
    private static final int ARENA_Y_PAD_BELOW = 8;

    /**
     * Register the god to this tower and trigger the spawn sequence.
     * @return true if the sequence started; false if god data was missing or already assigned
     */
    public static boolean spawnForGod(ServerLevel level, BlockPos towerPos, ResourceLocation godId) {
        GodDefinition god = RunicGodsDataManager.getGods().get(godId);
        if (god == null) {
            RunicGodsMod.LOGGER.warn("[RunicGods] BABT: no god definition for {} — skipping spawn", godId);
            return false;
        }

        GodWorldState state = GodWorldState.get(level.getServer());
        String godIdKey = godId.toString();

        if (state.isGodAssigned(godIdKey)) {
            // Another tower has already claimed this god. For now, skip this tower
            // so we don't create duplicate arena bounds.
            RunicGodsMod.LOGGER.debug("[RunicGods] BABT: {} already assigned — skipping tower at {}", godIdKey, towerPos);
            return false;
        }

        int r = Math.max(8, (int) god.boss().leashRadius());
        BoundingBox bounds = new BoundingBox(
                towerPos.getX() - r, towerPos.getY() - ARENA_Y_PAD_BELOW, towerPos.getZ() - r,
                towerPos.getX() + r, towerPos.getY() + ARENA_Y_PAD_ABOVE, towerPos.getZ() + r
        );
        String dim = level.dimension().location().toString();
        state.registerTower(godIdKey, towerPos, bounds, dim);

        TowerAssignment assignment = state.getTower(godIdKey).orElse(null);
        if (assignment == null) {
            RunicGodsMod.LOGGER.error("[RunicGods] BABT: registerTower succeeded but getTower returned empty for {}", godIdKey);
            return false;
        }

        BossSpawnAnimationHandler.beginSpawnSequence(level, state, assignment);
        RunicGodsMod.LOGGER.info("[RunicGods] BABT: triggered spawn of {} at {} in {}", godIdKey, towerPos, dim);
        return true;
    }
}
