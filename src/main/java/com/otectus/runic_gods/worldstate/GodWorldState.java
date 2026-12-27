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

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Persistent per-world registry of arenas, per-player boss progress and the
 * unique-reward ledger.
 *
 * Schema 5 keys arenas by a stable arena id rather than by god, so one god may
 * have several arenas and identical coordinates in two dimensions are two
 * arenas. A schema 4 file's god-keyed tower records migrate to the tower arena
 * their own anchor names, deterministically; the original block is kept under
 * {@code LegacyTowers} as a recovery record.
 */
public class GodWorldState extends SavedData {
    private static final String DATA_NAME = "runic_gods_world_state";
    /** Current on-disk layout. Schema 6 (0.4.0) adds sacred sites, settlement faith, world omens, and seasonal plot cooldowns. */
    public static final int SCHEMA_VERSION = 6;
    /** NBT key holding the per-player boss progress list. Absent before schema 3. */
    public static final String PLAYER_PROGRESS_KEY = "PlayerProgress";
    private static final String PROGRESS_PLAYER = "Player";
    private static final String PROGRESS_GODS = "Gods";
    private final Map<String, TowerAssignment> arenas = new LinkedHashMap<>();
    private final Map<UUID, Map<String, BossProgress>> playerProgress = new HashMap<>();
    private final RewardLedger rewards = new RewardLedger();
    private final com.otectus.runic_gods.rivalry.RivalryLedger rivalry = new com.otectus.runic_gods.rivalry.RivalryLedger();
    private final com.otectus.runic_gods.site.SacredSiteRegistry sacredSites = new com.otectus.runic_gods.site.SacredSiteRegistry();
    private final com.otectus.runic_gods.order.SettlementFaithRegistry settlements = new com.otectus.runic_gods.order.SettlementFaithRegistry();
    private final com.otectus.runic_gods.omen.WorldOmenState worldOmen = new com.otectus.runic_gods.omen.WorldOmenState();
    private final Map<String, Long> seasonalPlotCooldowns = new LinkedHashMap<>();
    @Nullable
    private CompoundTag legacyTowers;
    private int schemaVersion = SCHEMA_VERSION;
    /**
     * True for a world that existed before 0.3.0. The AUTO profile keeps such a
     * world on Classic so an upgrade never silently changes its clocks; files
     * written by 0.3.0 record the flag explicitly.
     */
    private boolean legacyWorld;

    public GodWorldState() {
    }

    private GodWorldState(CompoundTag tag) {
        schemaVersion = tag.contains("SchemaVersion") ? tag.getInt("SchemaVersion") : 1;
        legacyWorld = tag.contains("LegacyWorld") ? tag.getBoolean("LegacyWorld") : true;
        if (schemaVersion >= 5) {
            CompoundTag arenasTag = tag.getCompound("Arenas");
            for (String key : arenasTag.getAllKeys()) {
                TowerAssignment loaded = TowerAssignment.fromTag(key, arenasTag.getCompound(key));
                arenas.put(loaded.arenaId(), loaded);
            }
            if (tag.contains("LegacyTowers", Tag.TAG_COMPOUND)) {
                legacyTowers = tag.getCompound("LegacyTowers").copy();
            }
        } else {
            // Schema <= 4: one tower per god, keyed by the god's id.
            CompoundTag towersTag = tag.getCompound("Towers");
            for (String godKey : towersTag.getAllKeys()) {
                CompoundTag recordTag = towersTag.getCompound(godKey);
                TowerAssignment loaded = TowerAssignment.fromTag(godKey, recordTag);
                if (schemaVersion < 4) {
                    loaded = migrateTowerTo4(godKey, recordTag, loaded);
                }
                if (arenas.containsKey(loaded.arenaId())) {
                    // Two gods recorded at one anchor: keep both, deterministically.
                    loaded = loaded.withArenaId(loaded.arenaId() + "#" + loaded.godId());
                }
                arenas.put(loaded.arenaId(), loaded);
            }
            if (!towersTag.isEmpty()) {
                legacyTowers = towersTag.copy();
                RunicGodsMod.LOGGER.info("Migrated {} tower record(s) to schema {} arena records; the originals are kept"
                        + " under LegacyTowers", towersTag.size(), SCHEMA_VERSION);
            }
        }
        playerProgress.putAll(loadPlayerProgress(tag));
        if (tag.contains("Rewards", Tag.TAG_LIST)) {
            rewards.load(tag.getList("Rewards", Tag.TAG_COMPOUND));
        }
        if (tag.contains("Rivalry", Tag.TAG_COMPOUND)) {
            rivalry.load(tag.getCompound("Rivalry"));
        }
        if (tag.contains("SacredSites", Tag.TAG_LIST)) {
            sacredSites.load(tag.getList("SacredSites", Tag.TAG_COMPOUND));
        }
        if (tag.contains("SettlementFaith", Tag.TAG_LIST)) {
            settlements.load(tag.getList("SettlementFaith", Tag.TAG_COMPOUND));
        }
        if (tag.contains("WorldOmen", Tag.TAG_COMPOUND)) {
            worldOmen.load(tag.getCompound("WorldOmen"));
        }
        if (tag.contains("SeasonalPlots", Tag.TAG_COMPOUND)) {
            CompoundTag plots = tag.getCompound("SeasonalPlots");
            for (String key : plots.getAllKeys()) {
                seasonalPlotCooldowns.put(key, plots.getLong(key));
            }
        }
        if (schemaVersion < SCHEMA_VERSION) {
            schemaVersion = SCHEMA_VERSION;
            setDirty();
        }
    }

    /** Reads a saved state without a level behind it, so the layout can be tested. */
    public static GodWorldState load(CompoundTag tag) {
        return new GodWorldState(tag);
    }

    /**
     * Schema 3 let a record claim a live boss with no entity id and a dead boss
     * with no way back. {@link TowerAssignment#fromTag} already lands on the
     * nearest legal shape; this only reports what the read had to change, and
     * is a no-op on a file that was written at schema 4.
     */
    private static TowerAssignment migrateTowerTo4(String godId, CompoundTag recordTag,
                                                   TowerAssignment loaded) {
        boolean wasAlive = recordTag.getBoolean("BossAlive");
        boolean hadUUID = recordTag.hasUUID("BossEntityUUID");
        if (wasAlive && !hadUUID) {
            RunicGodsMod.LOGGER.info("Migrating {} to schema 4: alive with no boss entity id,"
                    + " now awaiting respawn", godId);
        } else if (!wasAlive && hadUUID) {
            RunicGodsMod.LOGGER.info("Migrating {} to schema 4: dropping stale boss entity id", godId);
        } else if (!wasAlive && recordTag.getLong("RespawnDueTime") <= 0L
                && !recordTag.getBoolean("AwaitingPlayerSpawn")) {
            RunicGodsMod.LOGGER.info("Migrating {} to schema 4: dead with no respawn deadline,"
                    + " now awaiting a player", godId);
        }
        return loaded;
    }

    /** Whether this world predates 0.3.0; AUTO resolves to Classic for it. */
    /** How many 0.2 tower records this world keeps under LegacyTowers, for the migration report. */
    public int legacyTowerCount() {
        return legacyTowers == null ? 0 : legacyTowers.size();
    }

    public boolean isLegacyWorld() {
        return legacyWorld;
    }

    /** A pre-0.3.0 player record was loaded here: the world is a legacy world from now on. */
    public void markLegacyWorld() {
        if (!legacyWorld) {
            legacyWorld = true;
            setDirty();
            RunicGodsMod.LOGGER.info("A pre-0.3.0 player record was loaded; this world keeps the Classic profile under AUTO");
        }
    }

    /** The layout this state was read at; equals {@link #SCHEMA_VERSION} after a migration. */
    public int schemaVersion() {
        return schemaVersion;
    }

    public static GodWorldState get(MinecraftServer server) {
        DimensionDataStorage storage = server.overworld().getDataStorage();
        return storage.computeIfAbsent(
                new SavedData.Factory<>(GodWorldState::new, (tag, provider) -> GodWorldState.load(tag)),
                DATA_NAME
        );
    }

    // --- Arenas ---

    public Optional<TowerAssignment> getArena(String arenaId) {
        return Optional.ofNullable(arenas.get(arenaId));
    }

    public Collection<TowerAssignment> getAllArenas() {
        return Collections.unmodifiableCollection(arenas.values());
    }

    /** Every arena of one god, in a stable order. */
    public List<TowerAssignment> arenasFor(String godId) {
        List<TowerAssignment> out = new ArrayList<>();
        for (TowerAssignment arena : arenas.values()) {
            if (arena.godId().equals(godId)) out.add(arena);
        }
        return out;
    }

    /** The arena a boss entity belongs to, by the entity id it records. */
    public Optional<TowerAssignment> arenaForBoss(UUID bossEntity) {
        for (TowerAssignment arena : arenas.values()) {
            if (bossEntity.equals(arena.bossEntityUUID())) return Optional.of(arena);
        }
        return Optional.empty();
    }

    /** The nearest arena of {@code godId} in {@code dimension}, or empty. */
    public Optional<TowerAssignment> nearestArena(String godId, String dimension, BlockPos from) {
        TowerAssignment nearest = null;
        double best = Double.MAX_VALUE;
        for (TowerAssignment arena : arenas.values()) {
            if (!arena.godId().equals(godId) || !arena.dimension().equals(dimension)) continue;
            double distance = arena.center().distSqr(from);
            if (distance < best) {
                best = distance;
                nearest = arena;
            }
        }
        return Optional.ofNullable(nearest);
    }

    /** Battletower arenas of a god; Challenge Rite arenas are temporary and never counted. */
    public int towerArenaCount(String godId) {
        int count = 0;
        for (TowerAssignment arena : arenas.values()) {
            if (arena.godId().equals(godId) && arena.source() == TowerAssignment.Source.BATTLETOWER) count++;
        }
        return count;
    }

    /** Live Challenge Rite arenas on the whole server. */
    public int riteArenaCount() {
        int count = 0;
        for (TowerAssignment arena : arenas.values()) {
            if (arena.source() == TowerAssignment.Source.RITE) count++;
        }
        return count;
    }

    public void putArena(TowerAssignment record) {
        arenas.put(record.arenaId(), record);
        setDirty();
    }

    public void removeArena(String arenaId) {
        if (arenas.remove(arenaId) != null) {
            setDirty();
        }
    }

    // --- 0.2 single-tower view, kept for callers that predate arena ids ---

    /** True when a Battletower arena already belongs to this god. */
    public boolean isGodAssigned(String godId) {
        return towerArenaCount(godId) > 0;
    }

    /** The first arena of a god. Prefer {@link #getArena} with the boss's own arena id. */
    public Optional<TowerAssignment> getTower(String godId) {
        List<TowerAssignment> found = arenasFor(godId);
        return found.isEmpty() ? Optional.empty() : Optional.of(found.get(0));
    }

    public Collection<TowerAssignment> getAllTowers() {
        return getAllArenas();
    }

    public Optional<TowerAssignment> findTowerForGod(String godId, String dimension) {
        for (TowerAssignment arena : arenasFor(godId)) {
            if (arena.dimension().equals(dimension)) return Optional.of(arena);
        }
        return Optional.empty();
    }

    public Optional<TowerAssignment> findNearestTower(String dimension, BlockPos from) {
        TowerAssignment nearest = null;
        double nearestDistSq = Double.MAX_VALUE;
        for (TowerAssignment record : arenas.values()) {
            if (!record.dimension().equals(dimension)) continue;
            double distSq = record.center().distSqr(from);
            if (distSq < nearestDistSq) {
                nearestDistSq = distSq;
                nearest = record;
            }
        }
        return Optional.ofNullable(nearest);
    }

    /** Stores a record under its own arena id; the god argument is kept for old callers only. */
    public void setTower(String godId, TowerAssignment record) {
        putArena(record);
    }

    /** Drops every arena, all player progress and every reward claim. Only GameTests need this. */
    public void clearAllForTests() {
        arenas.clear();
        playerProgress.clear();
        rewards.load(new ListTag());
        sacredSites.clear();
        settlements.clear();
        worldOmen.clearAll();
        seasonalPlotCooldowns.clear();
        setDirty();
    }

    // --- Living Pantheon world registries ---

    public com.otectus.runic_gods.site.SacredSiteRegistry sacredSites() {
        return sacredSites;
    }

    public com.otectus.runic_gods.order.SettlementFaithRegistry settlements() {
        return settlements;
    }

    public com.otectus.runic_gods.omen.WorldOmenState worldOmen() {
        return worldOmen;
    }

    /** Last game tick Seasonal Rite advanced the crop plot {@code key}, or -1 if unrecorded. */
    public long seasonalPlotLastTick(String key) {
        return seasonalPlotCooldowns.getOrDefault(key, -1L);
    }

    /** Records that Seasonal Rite advanced {@code key} at {@code nowTick}, pruning stale entries. */
    public void recordSeasonalPlot(String key, long nowTick, long cooldownTicks) {
        if (seasonalPlotCooldowns.size() > 4096) {
            seasonalPlotCooldowns.entrySet().removeIf(entry -> nowTick - entry.getValue() >= cooldownTicks);
        }
        seasonalPlotCooldowns.put(key, nowTick);
        setDirty();
    }

    public void clearSeasonalPlotsForTests() {
        if (!seasonalPlotCooldowns.isEmpty()) {
            seasonalPlotCooldowns.clear();
            setDirty();
        }
    }

    // --- Rewards ---

    public RewardLedger rewards() {
        return rewards;
    }

    /** Regional rival standing; persisted with the world, changed only through {@code RivalryService}. */
    public com.otectus.runic_gods.rivalry.RivalryLedger rivalry() {
        return rivalry;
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

    /**
     * The arena's avatar was defeated. A tower schedules its return; a Challenge
     * Rite arena has done its work and is removed.
     */
    public void markBossKilled(String arenaId, long gameTime, int respawnDelayTicks) {
        TowerAssignment old = arenas.get(arenaId);
        if (old == null) {
            RunicGodsMod.LOGGER.debug("No arena {} to mark killed (unplaced or test boss)", arenaId);
            return;
        }
        if (!old.respawns()) {
            removeArena(arenaId);
            return;
        }
        int scaledDelay = Math.max(1, (int) Math.round(respawnDelayTicks * respawnMultiplier()));
        arenas.put(arenaId, old.markDead(gameTime, gameTime + scaledDelay));
        setDirty();
    }

    /**
     * The boss is gone without having been killed - discarded, or reconciled
     * away because no entity answered to its id. The kill time stands; only the
     * return deadline moves. A Challenge Rite arena is released.
     */
    public void markBossLost(String arenaId, long gameTime, int respawnDelayTicks) {
        TowerAssignment old = arenas.get(arenaId);
        if (old == null) return;
        if (!old.bossAlive()) return;
        if (!old.respawns()) {
            removeArena(arenaId);
            return;
        }
        int scaledDelay = Math.max(1, (int) Math.round(respawnDelayTicks * respawnMultiplier()));
        arenas.put(arenaId, old.markDead(old.lastKilledTime(), gameTime + scaledDelay));
        setDirty();
    }

    public void markBossSpawned(String arenaId, UUID entityUUID) {
        TowerAssignment old = arenas.get(arenaId);
        if (old == null) {
            RunicGodsMod.LOGGER.warn("Cannot mark boss spawned for unknown arena {}", arenaId);
            return;
        }
        arenas.put(arenaId, old.markAlive(entityUUID));
        setDirty();
    }

    private static double respawnMultiplier() {
        try {
            return RunicGodsConfig.COMMON.bossRespawnDelayMultiplier.get();
        } catch (RuntimeException e) {
            return 1.0;
        }
    }

    // --- SavedData Contract ---

    @Override
    public CompoundTag save(CompoundTag root, net.minecraft.core.HolderLookup.Provider registries) {
        return save(root);
    }

    public CompoundTag save(CompoundTag root) {
        CompoundTag arenasTag = new CompoundTag();
        for (var entry : arenas.entrySet()) {
            arenasTag.put(entry.getKey(), entry.getValue().toTag());
        }
        root.put("Arenas", arenasTag);
        if (legacyTowers != null) {
            root.put("LegacyTowers", legacyTowers.copy());
        }
        root.put(PLAYER_PROGRESS_KEY, savePlayerProgress(playerProgress));
        root.put("Rewards", rewards.save());
        root.put("Rivalry", rivalry.save());
        root.put("SacredSites", sacredSites.save());
        root.put("SettlementFaith", settlements.save());
        root.put("WorldOmen", worldOmen.save());
        if (!seasonalPlotCooldowns.isEmpty()) {
            CompoundTag plots = new CompoundTag();
            seasonalPlotCooldowns.forEach(plots::putLong);
            root.put("SeasonalPlots", plots);
        }
        root.putInt("SchemaVersion", SCHEMA_VERSION);
        root.putBoolean("LegacyWorld", legacyWorld);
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
