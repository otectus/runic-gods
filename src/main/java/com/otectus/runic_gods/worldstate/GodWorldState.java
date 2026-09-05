package com.otectus.runic_gods.worldstate;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.config.RunicGodsConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.DimensionDataStorage;

import java.util.*;

/**
 * Persistent per-world registry of god → BrassAmber Battletower assignments.
 * Replaces the former temple-structure tracker. One entry per god per world.
 */
public class GodWorldState extends SavedData {
    private static final String DATA_NAME = "runic_gods_world_state";
    /** Current on-disk layout. Absent in files written before towers were transactional. */
    private static final int SCHEMA_VERSION = 3;
    /** NBT key holding the per-player boss progress list. Absent before schema 3. */
    public static final String PLAYER_PROGRESS_KEY = "PlayerProgress";
    private static final String PROGRESS_PLAYER = "Player";
    private static final String PROGRESS_GODS = "Gods";
    private final Map<String, TowerAssignment> towers = new HashMap<>();
    private final Map<UUID, Map<String, BossProgress>> playerProgress = new HashMap<>();
    private int schemaVersion = SCHEMA_VERSION;

    public GodWorldState() {
    }

    private GodWorldState(CompoundTag tag) {
        schemaVersion = tag.contains("SchemaVersion") ? tag.getInt("SchemaVersion") : 1;
        CompoundTag towersTag = tag.getCompound("Towers");
        for (String key : towersTag.getAllKeys()) {
            CompoundTag recordTag = towersTag.getCompound(key);
            towers.put(key, TowerAssignment.fromTag(key, recordTag));
        }
        playerProgress.putAll(loadPlayerProgress(tag));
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

    /** Drops every tower assignment and all player progress. Only GameTests need this. */
    public void clearAllForTests() {
        towers.clear();
        playerProgress.clear();
        setDirty();
    }

    // --- Per-Player Boss Progress ---

    /** A player's standing against one god; {@link BossProgress#NONE} when untouched. */
    public BossProgress getProgress(UUID player, ResourceLocation godId) {
        Map<String, BossProgress> perGod = playerProgress.get(player);
        if (perGod == null) return BossProgress.NONE;
        return perGod.getOrDefault(godId.toString(), BossProgress.NONE);
    }

    public void setProgress(UUID player, ResourceLocation godId, BossProgress progress) {
        playerProgress.computeIfAbsent(player, k -> new HashMap<>())
                .put(godId.toString(), progress);
        setDirty();
    }

    /** Every god this player has a record for, keyed by god id string. */
    public Map<String, BossProgress> getAllProgress(UUID player) {
        Map<String, BossProgress> perGod = playerProgress.get(player);
        return perGod == null ? Map.of() : Collections.unmodifiableMap(perGod);
    }

    /** Forgets everything one player has done to every god. */
    public void clearProgress(UUID player) {
        playerProgress.remove(player);
        setDirty();
    }

    public void markBossKilled(String godId, long gameTime, int respawnDelayTicks) {
        TowerAssignment old = towers.get(godId);
        if (old == null) {
            RunicGodsMod.LOGGER.warn("Cannot mark boss killed for unknown god {}", godId);
            return;
        }
        int scaledDelay = Math.max(1, (int) Math.round(
                respawnDelayTicks * RunicGodsConfig.COMMON.bossRespawnDelayMultiplier.get()));
        towers.put(godId, old.withBossKilled(gameTime, scaledDelay));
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
        root.put(PLAYER_PROGRESS_KEY, savePlayerProgress(playerProgress));
        root.putInt("SchemaVersion", SCHEMA_VERSION);
        return root;
    }

    /**
     * Encodes the progress map as a list of {@code {Player: UUID, Gods: {...}}}
     * compounds. Static so the encoding can be tested without a level.
     */
    public static ListTag savePlayerProgress(Map<UUID, Map<String, BossProgress>> progress) {
        ListTag list = new ListTag();
        for (var playerEntry : progress.entrySet()) {
            if (playerEntry.getValue().isEmpty()) continue;
            CompoundTag entryTag = new CompoundTag();
            entryTag.putUUID(PROGRESS_PLAYER, playerEntry.getKey());
            CompoundTag godsTag = new CompoundTag();
            for (var godEntry : playerEntry.getValue().entrySet()) {
                godsTag.put(godEntry.getKey(), godEntry.getValue().toTag());
            }
            entryTag.put(PROGRESS_GODS, godsTag);
            list.add(entryTag);
        }
        return list;
    }

    /** Reads the progress map back; an absent key yields an empty map. */
    public static Map<UUID, Map<String, BossProgress>> loadPlayerProgress(CompoundTag root) {
        Map<UUID, Map<String, BossProgress>> progress = new HashMap<>();
        if (root == null || !root.contains(PLAYER_PROGRESS_KEY, Tag.TAG_LIST)) {
            return progress;
        }
        ListTag list = root.getList(PLAYER_PROGRESS_KEY, Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag entryTag = list.getCompound(i);
            if (!entryTag.hasUUID(PROGRESS_PLAYER)) continue;
            CompoundTag godsTag = entryTag.getCompound(PROGRESS_GODS);
            Map<String, BossProgress> perGod = new HashMap<>();
            for (String godId : godsTag.getAllKeys()) {
                perGod.put(godId, BossProgress.fromTag(godsTag.getCompound(godId)));
            }
            progress.put(entryTag.getUUID(PROGRESS_PLAYER), perGod);
        }
        return progress;
    }
}
