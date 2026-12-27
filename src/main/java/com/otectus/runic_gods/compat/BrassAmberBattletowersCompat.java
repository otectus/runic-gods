package com.otectus.runic_gods.compat;

import net.minecraft.core.registries.BuiltInRegistries;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.config.RunicGodsConfig;
import com.otectus.runic_gods.data.GodDefinition;
import com.otectus.runic_gods.data.RunicGodsDataManager;
import com.otectus.runic_gods.worldstate.GodWorldState;
import com.otectus.runic_gods.worldstate.TowerAssignment;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Comparator;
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
 *
 * <p>A BABT tower learns that its guardian died from the golem itself: the
 * golem's {@code die} finds the tower's obelisk entity and sets its public
 * {@code golemDead} flag, and the obelisk's tick then unlocks and fills the
 * golem chest and spawns the collapse. A replaced golem never dies, so the
 * avatar's defeat does the same through {@link #conquer} - without that the
 * golem chest stayed locked and the tower stood forever.
 */
@EventBusSubscriber(modid = RunicGodsMod.MODID)
public final class BrassAmberBattletowersCompat {
    private BrassAmberBattletowersCompat() {}

    /** What the golem-replacement adapter can do in this install. */
    public enum AdapterStatus {
        /** BABT is present and the adapter is watching for its golems. */
        ACTIVE,
        /** BABT is present but the integration is switched off in config. */
        DISABLED,
        /** BABT is not installed; bosses come from the standalone flow only. */
        ABSENT
    }

    /** Where the adapter stands right now, without touching the world. */
    public static AdapterStatus status() {
        if (!ModList.get().isLoaded(TowerType.BABT_MODID)) return AdapterStatus.ABSENT;
        if (!RunicGodsConfig.COMMON.babtIntegrationEnabled.get()) return AdapterStatus.DISABLED;
        return AdapterStatus.ACTIVE;
    }

    /**
     * One line at startup saying whether god bosses will come from towers. The
     * adapter is optional: with BABT absent the standalone rune-locator flow is
     * the whole progression path, which is not an error.
     */
    public static void reportStatus() {
        AdapterStatus status = status();
        switch (status) {
            case ACTIVE -> RunicGodsMod.LOGGER.info(
                    "[RunicGods] BattleTowers adapter ACTIVE: {} is loaded, tower golems will be"
                            + " replaced by god bosses", TowerType.BABT_MODID);
            case DISABLED -> RunicGodsMod.LOGGER.info(
                    "[RunicGods] BattleTowers adapter DISABLED: {} is loaded but"
                            + " babtIntegrationEnabled is false", TowerType.BABT_MODID);
            case ABSENT -> RunicGodsMod.LOGGER.info(
                    "[RunicGods] BattleTowers adapter ABSENT: {} is not installed; god bosses come"
                            + " from commands or the spawning API; standalone rune binding remains available", TowerType.BABT_MODID);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onEntityJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide()) return;
        // A golem read back from a chunk is one that was left standing (no god was free, or it
        // predates the install) and may be mid-fight. It is never swapped out, and this event can
        // fire before its chunk is ready, when spawning anything would risk a load deadlock.
        if (event.loadedFromDisk()) return;
        if (!RunicGodsConfig.COMMON.babtIntegrationEnabled.get()) return;
        if (!ModList.get().isLoaded(TowerType.BABT_MODID)) return;

        Entity entity = event.getEntity();
        ResourceLocation typeId = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType());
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
     * rolls a god from the gods that may still claim a tower, and spawns it.
     * Never touches the golem entity, so it can be driven directly by tests.
     */
    public static BossSpawnResult handleGolemJoin(ServerLevel level, BlockPos pos,
                                                  ResourceLocation golemTypeId, Holder<Biome> biome) {
        Optional<TowerType> towerOpt = TowerType.fromGolemEntityId(golemTypeId);
        if (towerOpt.isEmpty()) return BossSpawnResult.NO_ELIGIBLE_GOD;
        TowerType tower = towerOpt.get();

        GodWorldState state = GodWorldState.get(level.getServer());
        List<GodDefinition> candidates = new ArrayList<>();
        int cap = RunicGodsConfig.COMMON.maxArenasPerGod.get();
        for (GodDefinition god : RunicGodsDataManager.getGods().values()) {
            // A god may claim towers until it holds the configured number (0: no limit).
            if (cap <= 0 || state.towerArenaCount(god.id().toString()) < cap) candidates.add(god);
        }
        if (candidates.isEmpty()) return BossSpawnResult.NO_ELIGIBLE_GOD;

        RandomSource random = level.getRandom();
        double wildcardChance = RunicGodsConfig.COMMON.babtWildcardChance.get();
        Optional<ResourceLocation> godIdOpt =
                BiomeGodMapper.assign(tower, biome, random, wildcardChance, candidates);
        if (godIdOpt.isEmpty()) return BossSpawnResult.NO_ELIGIBLE_GOD;

        return GodBossSpawner.trySpawnForGod(level, pos, godIdOpt.get(), tower);
    }

    // --- The tower hears of its guardian's defeat ---

    /** How far from the golem's spawn point the golem itself looks for its tower's obelisk. */
    private static final double OBELISK_SEARCH_HORIZONTAL = 60.0;
    private static final double OBELISK_SEARCH_VERTICAL = 115.0;

    /**
     * What telling a tower of its avatar's defeat did.
     *
     * @param found      a BABT tower obelisk answered for this arena
     * @param firstNotice this call is the one that told it (the guardian was not dead before)
     * @param collapses  conquered towers come down ({@code collapseConqueredTowers}), so the
     *                   arena is given up and its god may claim another tower
     * @param tower      which tower it is, when found
     */
    public record Conquest(boolean found, boolean firstNotice, boolean collapses, @Nullable TowerType tower) {
        static final Conquest NONE = new Conquest(false, false, false, null);
    }

    /**
     * The obelisk of the BABT tower whose golem spawned at {@code center}, searched the
     * way the golem searches for it, nearest first. Empty when BABT is absent or
     * no obelisk entity is loaded there.
     */
    public static Optional<Entity> findTowerObelisk(ServerLevel level, BlockPos center) {
        if (!ModList.get().isLoaded(TowerType.BABT_MODID)) return Optional.empty();
        AABB area = new AABB(center).inflate(OBELISK_SEARCH_HORIZONTAL, OBELISK_SEARCH_VERTICAL,
                OBELISK_SEARCH_HORIZONTAL);
        return level.getEntities((Entity) null, area, e -> obeliskType(e).isPresent()).stream()
                .filter(Entity::isAlive)
                .min(Comparator.comparingDouble(e -> horizontalDistanceSqr(e, center)));
    }

    public static Optional<TowerType> obeliskType(Entity entity) {
        return TowerType.fromObeliskEntityId(BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()));
    }

    /**
     * The guardian loot an avatar rolls in its golem's place: the tower's golem
     * table, but only while that tower has not yet heard of a defeat, so each
     * tower yields its guardian eye once, as it would with its own golem.
     */
    public static Optional<ResourceLocation> pendingGuardianLoot(ServerLevel level, TowerAssignment arena) {
        if (arena.source() != TowerAssignment.Source.BATTLETOWER) return Optional.empty();
        return findTowerObelisk(level, arena.center())
                .filter(obelisk -> !isGolemDead(obelisk))
                .flatMap(BrassAmberBattletowersCompat::obeliskType)
                .map(TowerType::golemLootTable);
    }

    /**
     * Tells the tower of a Battletower arena that its guardian is dead, exactly
     * as the golem's own death does. With {@code collapseConqueredTowers} off the
     * collapse is marked as already spawned, so the golem chest opens and the tower
     * stands. Idempotent: an obelisk that already knows reports {@code firstNotice=false}.
     */
    public static Conquest conquer(ServerLevel level, TowerAssignment arena) {
        if (arena.source() != TowerAssignment.Source.BATTLETOWER) return Conquest.NONE;
        Optional<Entity> found = findTowerObelisk(level, arena.center());
        if (found.isEmpty()) return Conquest.NONE;
        Entity obelisk = found.get();
        TowerType tower = obeliskType(obelisk).orElse(null);
        boolean collapse = RunicGodsConfig.COMMON.babtCollapseConqueredTowers.get();
        boolean first = !isGolemDead(obelisk);
        if (first) {
            if (!markGolemDead(obelisk, collapse)) {
                RunicGodsMod.LOGGER.warn("[RunicGods] BABT: could not tell the {} tower obelisk at {} that its"
                        + " guardian ({}) fell; its golem chest stays locked", tower, obelisk.blockPosition(), arena.godId());
                return Conquest.NONE;
            }
            RunicGodsMod.LOGGER.info("[RunicGods] BABT: {} tower at {} conquered from {}; golem chest unlocking, {}",
                    tower, obelisk.blockPosition(), arena.godId(), collapse ? "tower collapsing" : "tower standing");
        }
        // A tower that comes down cannot host its avatar again; one kept standing still can.
        return new Conquest(true, first, collapse, tower);
    }

    static boolean isGolemDead(Entity obelisk) {
        Boolean value = readFlag(obelisk, "golemDead");
        return value != null ? value : obelisk.saveWithoutId(new CompoundTag()).getBoolean("GolemDead");
    }

    /**
     * Sets {@code golemDead} (and, to keep the tower standing, {@code destructionSpawned})
     * on the obelisk. Both are public fields BABT itself writes; when a future BABT
     * renames them the same flags are written through the entity's saved data,
     * whose keys worlds depend on.
     */
    private static boolean markGolemDead(Entity obelisk, boolean collapse) {
        boolean direct = writeFlag(obelisk, "golemDead", true)
                && (collapse || writeFlag(obelisk, "destructionSpawned", true));
        if (!direct) {
            try {
                CompoundTag tag = obelisk.saveWithoutId(new CompoundTag());
                tag.putBoolean("GolemDead", true);
                if (!collapse) tag.putBoolean("DestructionSpawned", true);
                obelisk.load(tag);
            } catch (RuntimeException e) {
                RunicGodsMod.LOGGER.debug("[RunicGods] BABT obelisk data write failed: {}", e.toString());
                return false;
            }
        }
        return isGolemDead(obelisk);
    }

    @Nullable
    private static Boolean readFlag(Entity entity, String name) {
        Field field = publicBooleanField(entity, name);
        if (field == null) return null;
        try {
            return field.getBoolean(entity);
        } catch (IllegalAccessException e) {
            return null;
        }
    }

    private static boolean writeFlag(Entity entity, String name, boolean value) {
        Field field = publicBooleanField(entity, name);
        if (field == null) return false;
        try {
            field.setBoolean(entity, value);
            return true;
        } catch (IllegalAccessException e) {
            return false;
        }
    }

    @Nullable
    private static Field publicBooleanField(Entity entity, String name) {
        try {
            Field field = entity.getClass().getField(name);
            return field.getType() == boolean.class ? field : null;
        } catch (NoSuchFieldException | SecurityException e) {
            return null;
        }
    }

    private static double horizontalDistanceSqr(Entity entity, BlockPos pos) {
        double dx = entity.getX() - (pos.getX() + 0.5);
        double dz = entity.getZ() - (pos.getZ() + 0.5);
        return dx * dx + dz * dz;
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
