package com.otectus.runic_gods.worldstate;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * A single god's assignment to a BrassAmber Battletower.
 * Replaces the former {@code StructureRecord} now that bosses spawn on BABT
 * towers instead of custom temples. Field semantics:
 * <ul>
 *   <li>{@code center} — the tower's top-room / golem-spawn position.</li>
 *   <li>{@code bounds} — a leash-radius AABB around that position (not the
 *       tower's actual geometry).</li>
 * </ul>
 */
public record TowerAssignment(
        String godId,
        BlockPos center,
        BoundingBox bounds,
        String dimension,
        long lastKilledTime,
        long respawnDueTime,
        boolean bossAlive,
        @Nullable UUID bossEntityUUID,
        boolean awaitingPlayerSpawn
) {
    public CompoundTag toTag() {
        CompoundTag tag = new CompoundTag();
        tag.putString("GodId", godId);
        tag.putInt("CenterX", center.getX());
        tag.putInt("CenterY", center.getY());
        tag.putInt("CenterZ", center.getZ());
        tag.putInt("BoundsMinX", bounds.minX());
        tag.putInt("BoundsMinY", bounds.minY());
        tag.putInt("BoundsMinZ", bounds.minZ());
        tag.putInt("BoundsMaxX", bounds.maxX());
        tag.putInt("BoundsMaxY", bounds.maxY());
        tag.putInt("BoundsMaxZ", bounds.maxZ());
        tag.putString("Dimension", dimension);
        tag.putLong("LastKilledTime", lastKilledTime);
        tag.putLong("RespawnDueTime", respawnDueTime);
        tag.putBoolean("BossAlive", bossAlive);
        tag.putBoolean("AwaitingPlayerSpawn", awaitingPlayerSpawn);
        if (bossEntityUUID != null) {
            tag.putUUID("BossEntityUUID", bossEntityUUID);
        }
        return tag;
    }

    public static TowerAssignment fromTag(String godId, CompoundTag tag) {
        BlockPos center = new BlockPos(
                tag.getInt("CenterX"),
                tag.getInt("CenterY"),
                tag.getInt("CenterZ")
        );
        BoundingBox bounds = new BoundingBox(
                tag.getInt("BoundsMinX"), tag.getInt("BoundsMinY"), tag.getInt("BoundsMinZ"),
                tag.getInt("BoundsMaxX"), tag.getInt("BoundsMaxY"), tag.getInt("BoundsMaxZ")
        );
        String dimension = tag.getString("Dimension");
        long lastKilledTime = tag.getLong("LastKilledTime");
        long respawnDueTime = tag.getLong("RespawnDueTime");
        boolean bossAlive = tag.getBoolean("BossAlive");
        UUID bossUUID = tag.hasUUID("BossEntityUUID") ? tag.getUUID("BossEntityUUID") : null;
        boolean awaitingPlayerSpawn = tag.getBoolean("AwaitingPlayerSpawn");

        return new TowerAssignment(godId, center, bounds, dimension,
                lastKilledTime, respawnDueTime, bossAlive, bossUUID, awaitingPlayerSpawn);
    }

    public TowerAssignment withBossKilled(long gameTime, int respawnDelayTicks) {
        return new TowerAssignment(godId, center, bounds, dimension,
                gameTime, gameTime + respawnDelayTicks, false, null, false);
    }

    public TowerAssignment withBossSpawned(UUID entityUUID) {
        return new TowerAssignment(godId, center, bounds, dimension,
                lastKilledTime, 0L, true, entityUUID, false);
    }

    /**
     * A sigil-called rematch: the boss is up again immediately, so any pending
     * respawn timer and queued player-triggered spawn are dropped.
     */
    public TowerAssignment withRematch(UUID entityUUID) {
        return new TowerAssignment(godId, center, bounds, dimension,
                lastKilledTime, 0L, true, entityUUID, false);
    }

    public TowerAssignment withBossAlive(boolean alive) {
        return new TowerAssignment(godId, center, bounds, dimension,
                lastKilledTime, respawnDueTime, alive, alive ? bossEntityUUID : null,
                awaitingPlayerSpawn);
    }

    public TowerAssignment withAwaitingPlayerSpawn(boolean awaiting) {
        return new TowerAssignment(godId, center, bounds, dimension,
                lastKilledTime, respawnDueTime, bossAlive, bossEntityUUID, awaiting);
    }
}
