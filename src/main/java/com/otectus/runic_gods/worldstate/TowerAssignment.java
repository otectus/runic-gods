package com.otectus.runic_gods.worldstate;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;
import java.util.UUID;

/**
 * One arena: a place where one god's avatar is fought.
 *
 * {@code arenaId} is the stable identity every lookup uses. A Battletower arena
 * derives it from its dimension and anchor, so the same tower always maps to
 * the same arena (a migrated 0.2 record included); a Challenge Rite arena gets
 * a fresh one. Field semantics:
 * <ul>
 *   <li>{@code center} — the tower's top-room / golem-spawn position, or the rite's spawn point.</li>
 *   <li>{@code bounds} — a leash-radius box around that position (not the tower's actual geometry).</li>
 *   <li>{@code summoner} — who performed a Challenge Rite; null for towers.</li>
 * </ul>
 * Three lifecycle shapes are legal and nothing else: alive with an entity id,
 * dead with a respawn deadline, and dead while awaiting player proximity. A
 * live boss without an id, a stale id on a dead boss and a dead boss with no
 * way back are all rejected by the constructor.
 */
public record TowerAssignment(
        String arenaId,
        Source source,
        String godId,
        BlockPos center,
        BoundingBox bounds,
        String dimension,
        long lastKilledTime,
        long respawnDueTime,
        boolean bossAlive,
        @Nullable UUID bossEntityUUID,
        boolean awaitingPlayerSpawn,
        @Nullable UUID summoner
) {
    /** Where an arena came from; decides whether its avatar returns after a victory. */
    public enum Source {
        /** A BrassAmber Battletower top, claimed when its golem would have spawned. Respawns. */
        BATTLETOWER,
        /** A player's Challenge Rite beside their monument. One encounter, never respawns. */
        RITE;

        public String key() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    public TowerAssignment {
        if (arenaId == null || arenaId.isEmpty()) {
            throw new IllegalArgumentException("TowerAssignment for " + godId + " has no arena id");
        }
        if (source == null) {
            source = Source.BATTLETOWER;
        }
        if (bossAlive && bossEntityUUID == null) {
            throw new IllegalArgumentException(
                    "TowerAssignment for " + godId + " is alive with no boss entity id");
        }
        if (!bossAlive && bossEntityUUID != null) {
            throw new IllegalArgumentException(
                    "TowerAssignment for " + godId + " is dead but still carries a boss entity id");
        }
        if (!bossAlive && respawnDueTime <= 0L && !awaitingPlayerSpawn) {
            throw new IllegalArgumentException(
                    "TowerAssignment for " + godId + " is dead with no respawn deadline");
        }
    }

    /** The deterministic id of the tower arena anchored at {@code center} in {@code dimension}. */
    public static String towerArenaId(String dimension, BlockPos center) {
        return "tower/" + dimension + "/" + center.getX() + "," + center.getY() + "," + center.getZ();
    }

    /**
     * A tower that has just been claimed for a god: nothing is up yet, and the
     * boss appears as soon as a player comes near.
     */
    public static TowerAssignment pending(String godId, BlockPos center, BoundingBox bounds,
                                          String dimension) {
        return new TowerAssignment(towerArenaId(dimension, center), Source.BATTLETOWER, godId, center, bounds,
                dimension, 0L, 0L, false, null, true, null);
    }

    /** A Challenge Rite arena about to receive its avatar. */
    public static TowerAssignment rite(UUID arenaUuid, String godId, BlockPos center, BoundingBox bounds,
                                       String dimension, UUID summoner) {
        return new TowerAssignment("rite/" + arenaUuid, Source.RITE, godId, center, bounds, dimension,
                0L, 0L, false, null, true, summoner);
    }

    /** The same record under another arena id (used to keep two legacy records from colliding). */
    public TowerAssignment withArenaId(String newId) {
        return new TowerAssignment(newId, source, godId, center, bounds, dimension, lastKilledTime, respawnDueTime,
                bossAlive, bossEntityUUID, awaitingPlayerSpawn, summoner);
    }

    public boolean respawns() {
        return source == Source.BATTLETOWER;
    }

    public CompoundTag toTag() {
        CompoundTag tag = new CompoundTag();
        tag.putString("ArenaId", arenaId);
        tag.putString("Source", source.name());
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
        if (summoner != null) {
            tag.putUUID("Summoner", summoner);
        }
        return tag;
    }

    /**
     * Reads one record. A 0.2 record was keyed by its god and has no arena id or
     * source; it becomes the tower arena its own anchor names.
     *
     * @param key the key the record was stored under: the arena id since schema
     *            5, the god id before
     */
    public static TowerAssignment fromTag(String key, CompoundTag tag) {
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
        String godId = tag.contains("GodId") ? tag.getString("GodId") : key;
        Source source;
        try {
            source = tag.contains("Source") ? Source.valueOf(tag.getString("Source")) : Source.BATTLETOWER;
        } catch (IllegalArgumentException e) {
            source = Source.BATTLETOWER;
        }
        String arenaId = tag.contains("ArenaId") && !tag.getString("ArenaId").isEmpty()
                ? tag.getString("ArenaId") : towerArenaId(dimension, center);
        long lastKilledTime = tag.getLong("LastKilledTime");
        long respawnDueTime = tag.getLong("RespawnDueTime");
        boolean bossAlive = tag.getBoolean("BossAlive");
        UUID bossUUID = tag.hasUUID("BossEntityUUID") ? tag.getUUID("BossEntityUUID") : null;
        boolean awaitingPlayerSpawn = tag.getBoolean("AwaitingPlayerSpawn");
        UUID summoner = tag.hasUUID("Summoner") ? tag.getUUID("Summoner") : null;

        return repaired(arenaId, source, godId, center, bounds, dimension,
                lastKilledTime, respawnDueTime, bossAlive, bossUUID, awaitingPlayerSpawn, summoner);
    }

    /**
     * Normalises a field set that predates the lifecycle invariants into the
     * nearest legal record. Idempotent: a legal record comes back unchanged.
     * <ul>
     *   <li>alive with no entity id becomes dead and awaiting a player;</li>
     *   <li>a stale id on a dead boss is dropped;</li>
     *   <li>a dead boss with neither deadline nor trigger starts awaiting.</li>
     * </ul>
     */
    public static TowerAssignment repaired(String arenaId, Source source, String godId, BlockPos center,
                                           BoundingBox bounds, String dimension, long lastKilledTime,
                                           long respawnDueTime, boolean bossAlive,
                                           @Nullable UUID bossEntityUUID, boolean awaitingPlayerSpawn,
                                           @Nullable UUID summoner) {
        boolean alive = bossAlive && bossEntityUUID != null;
        UUID entityUUID = alive ? bossEntityUUID : null;
        long respawnDue = alive ? 0L : respawnDueTime;
        boolean awaiting = alive ? false : (awaitingPlayerSpawn || respawnDue <= 0L);
        return new TowerAssignment(arenaId, source, godId, center, bounds, dimension,
                lastKilledTime, respawnDue, alive, entityUUID, awaiting, summoner);
    }

    /** The 0.2 shape, for callers that predate arena ids: a tower arena at its own anchor. */
    public static TowerAssignment repaired(String godId, BlockPos center, BoundingBox bounds,
                                           String dimension, long lastKilledTime,
                                           long respawnDueTime, boolean bossAlive,
                                           @Nullable UUID bossEntityUUID,
                                           boolean awaitingPlayerSpawn) {
        return repaired(towerArenaId(dimension, center), Source.BATTLETOWER, godId, center, bounds, dimension,
                lastKilledTime, respawnDueTime, bossAlive, bossEntityUUID, awaitingPlayerSpawn, null);
    }

    /**
     * The boss is up, and this is the entity that is it. A pending respawn and
     * a queued player trigger are both spent by the transition.
     */
    public TowerAssignment markAlive(UUID entityUUID) {
        if (entityUUID == null) {
            throw new IllegalArgumentException("markAlive needs the boss entity id for " + godId);
        }
        return new TowerAssignment(arenaId, source, godId, center, bounds, dimension,
                lastKilledTime, 0L, true, entityUUID, false, summoner);
    }

    /**
     * The boss is gone and owes a return at {@code respawnDueTime}. The entity
     * id goes with it, so nothing downstream can resolve a corpse.
     */
    public TowerAssignment markDead(long killedTime, long respawnDue) {
        return new TowerAssignment(arenaId, source, godId, center, bounds, dimension,
                killedTime, Math.max(1L, respawnDue), false, null, false, summoner);
    }

    public TowerAssignment withAwaitingPlayerSpawn(boolean awaiting) {
        if (bossAlive) return this;
        return repaired(arenaId, source, godId, center, bounds, dimension,
                lastKilledTime, respawnDueTime, false, null, awaiting, summoner);
    }
}
