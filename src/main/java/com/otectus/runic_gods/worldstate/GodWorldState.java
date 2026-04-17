package com.otectus.runic_gods.worldstate;

import com.otectus.runic_gods.RunicGodsMod;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.DimensionDataStorage;

import java.util.*;

/**
 * Persistent per-world registry of god → BrassAmber Battletower assignments.
 * Replaces the former temple-structure tracker. One entry per god per world.
 */
public class GodWorldState extends SavedData {
    private static final String DATA_NAME = "runic_gods_world_state";
    private final Map<String, TowerAssignment> towers = new HashMap<>();

    public GodWorldState() {
    }

    private GodWorldState(CompoundTag tag) {
        CompoundTag towersTag = tag.getCompound("Towers");
        for (String key : towersTag.getAllKeys()) {
            CompoundTag recordTag = towersTag.getCompound(key);
            towers.put(key, TowerAssignment.fromTag(key, recordTag));
        }
    }

    public static GodWorldState get(MinecraftServer server) {
        DimensionDataStorage storage = server.overworld().getDataStorage();
        return storage.computeIfAbsent(
                GodWorldState::new,
                GodWorldState::new,
                DATA_NAME
        );
    }

    // --- Query Methods ---

    public boolean isGodAssigned(String godId) {
        return towers.containsKey(godId);
    }

    public Optional<TowerAssignment> getTower(String godId) {
        return Optional.ofNullable(towers.get(godId));
    }

    public Collection<TowerAssignment> getAllTowers() {
        return Collections.unmodifiableCollection(towers.values());
    }

    /**
     * Look up the tower assigned to a specific god in the given dimension.
     */
    public Optional<TowerAssignment> findTowerForGod(String godId, String dimension) {
        TowerAssignment record = towers.get(godId);
        if (record != null && record.dimension().equals(dimension)) {
            return Optional.of(record);
        }
        return Optional.empty();
    }

    public Optional<TowerAssignment> findNearestTower(String dimension, BlockPos from) {
        TowerAssignment nearest = null;
        double nearestDistSq = Double.MAX_VALUE;
        for (TowerAssignment record : towers.values()) {
            if (!record.dimension().equals(dimension)) continue;
            double distSq = record.center().distSqr(from);
            if (distSq < nearestDistSq) {
                nearestDistSq = distSq;
                nearest = record;
            }
        }
        return Optional.ofNullable(nearest);
    }

    // --- Mutation Methods ---

    public void setTower(String godId, TowerAssignment record) {
        towers.put(godId, record);
        setDirty();
    }

    public void registerTower(String godId, BlockPos center, BoundingBox bounds, String dimension) {
        if (towers.containsKey(godId)) {
            RunicGodsMod.LOGGER.warn("Attempted to register duplicate tower assignment for god {}", godId);
            return;
        }
        TowerAssignment record = new TowerAssignment(
                godId, center, bounds, dimension,
                0L, 0L, false, null, false
        );
        towers.put(godId, record);
        setDirty();
        RunicGodsMod.LOGGER.info("Registered tower assignment for god {} at {} in {}", godId, center, dimension);
    }

    public void markBossKilled(String godId, long gameTime, int respawnDelayTicks) {
        TowerAssignment old = towers.get(godId);
        if (old == null) {
            RunicGodsMod.LOGGER.warn("Cannot mark boss killed for unknown god {}", godId);
            return;
        }
        towers.put(godId, old.withBossKilled(gameTime, respawnDelayTicks));
        setDirty();
    }

    public void markBossSpawned(String godId, UUID entityUUID) {
        TowerAssignment old = towers.get(godId);
        if (old == null) {
            RunicGodsMod.LOGGER.warn("Cannot mark boss spawned for unknown god {}", godId);
            return;
        }
        towers.put(godId, old.withBossSpawned(entityUUID));
        setDirty();
    }

    public void markBossAlive(String godId, boolean alive) {
        TowerAssignment old = towers.get(godId);
        if (old == null) return;
        towers.put(godId, old.withBossAlive(alive));
        setDirty();
    }

    // --- SavedData Contract ---

    @Override
    public CompoundTag save(CompoundTag root) {
        CompoundTag towersTag = new CompoundTag();
        for (var entry : towers.entrySet()) {
            towersTag.put(entry.getKey(), entry.getValue().toTag());
        }
        root.put("Towers", towersTag);
        return root;
    }
}
