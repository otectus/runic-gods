package com.otectus.runic_gods.worldstate;

import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Schema 3 files could claim a live boss with no entity behind it and a dead
 * boss with no way back. Loading one has to land on a legal record, say so on
 * disk, and read back identically the second time.
 */
class GodWorldStateMigrationTest {

    static {
        com.otectus.runic_gods.TestBootstrap.ensure();
    }

    private static final String LIAR = "runic_gods:aurex";
    private static final String STALE = "runic_gods:mortyss";

    /** A schema-3 tower entry written straight, without the current invariants. */
    private static CompoundTag towerTag(String godId, boolean alive, UUID bossUUID,
                                        long respawnDue, boolean awaiting) {
        CompoundTag tag = new CompoundTag();
        tag.putString("GodId", godId);
        tag.putInt("CenterX", 10);
        tag.putInt("CenterY", 70);
        tag.putInt("CenterZ", -30);
        tag.putInt("BoundsMinX", 0);
        tag.putInt("BoundsMinY", 60);
        tag.putInt("BoundsMinZ", -40);
        tag.putInt("BoundsMaxX", 20);
        tag.putInt("BoundsMaxY", 90);
        tag.putInt("BoundsMaxZ", -20);
        tag.putString("Dimension", "minecraft:the_nether");
        tag.putLong("LastKilledTime", 4_000L);
        tag.putLong("RespawnDueTime", respawnDue);
        tag.putBoolean("BossAlive", alive);
        tag.putBoolean("AwaitingPlayerSpawn", awaiting);
        if (bossUUID != null) tag.putUUID("BossEntityUUID", bossUUID);
        return tag;
    }

    private static CompoundTag schema3Root() {
        CompoundTag towers = new CompoundTag();
        towers.put(LIAR, towerTag(LIAR, true, null, 0L, false));
        towers.put(STALE, towerTag(STALE, false, UUID.randomUUID(), 0L, false));
        CompoundTag root = new CompoundTag();
        root.put("Towers", towers);
        root.putInt("SchemaVersion", 3);
        return root;
    }

    @Test
    void load_repairsSchema3RecordsAndStampsTheNewVersion() {
        GodWorldState state = GodWorldState.load(schema3Root());

        assertEquals(GodWorldState.SCHEMA_VERSION, state.schemaVersion());
        assertEquals(2, state.getAllArenas().size(), "two legacy records at one anchor collided");

        TowerAssignment liar = state.getTower(LIAR).orElseThrow();
        assertFalse(liar.bossAlive(), "a boss with no entity id is not alive");
        assertNull(liar.bossEntityUUID());
        assertTrue(liar.awaitingPlayerSpawn(), "the repaired record has a way back");

        TowerAssignment stale = state.getTower(STALE).orElseThrow();
        assertFalse(stale.bossAlive());
        assertNull(stale.bossEntityUUID(), "a dead boss keeps no entity id");
        assertTrue(stale.awaitingPlayerSpawn());
    }

    @Test
    void migration_roundTripsAndIsIdempotentOnASecondLoad() {
        GodWorldState migrated = GodWorldState.load(schema3Root());
        CompoundTag saved = migrated.save(new CompoundTag());
        assertEquals(GodWorldState.SCHEMA_VERSION, saved.getInt("SchemaVersion"));
        assertTrue(saved.contains("LegacyTowers"), "the original tower records were not kept for recovery");

        GodWorldState reloaded = GodWorldState.load(saved);
        CompoundTag savedAgain = reloaded.save(new CompoundTag());

        assertEquals(GodWorldState.SCHEMA_VERSION, reloaded.schemaVersion());
        assertEquals(saved, savedAgain, "a migrated file is unchanged by another load");
        for (String godId : new String[]{LIAR, STALE}) {
            assertEquals(migrated.getTower(godId).orElseThrow(),
                    reloaded.getTower(godId).orElseThrow());
        }
    }

    @Test
    void load_leavesALegalLiveRecordAlone() {
        UUID bossUUID = UUID.randomUUID();
        CompoundTag towers = new CompoundTag();
        towers.put(LIAR, towerTag(LIAR, true, bossUUID, 0L, false));
        CompoundTag root = new CompoundTag();
        root.put("Towers", towers);
        root.putInt("SchemaVersion", 3);

        TowerAssignment record = GodWorldState.load(root).getTower(LIAR).orElseThrow();

        assertTrue(record.bossAlive());
        assertEquals(bossUUID, record.bossEntityUUID());
    }

    @Test
    void identicalCoordinatesInTwoDimensionsAreTwoArenas() {
        GodWorldState state = new GodWorldState();
        net.minecraft.core.BlockPos at = new net.minecraft.core.BlockPos(5, 80, 5);
        net.minecraft.world.level.levelgen.structure.BoundingBox box =
                new net.minecraft.world.level.levelgen.structure.BoundingBox(0, 70, 0, 10, 90, 10);
        TowerAssignment overworld = TowerAssignment.pending(LIAR, at, box, "minecraft:overworld").markAlive(UUID.randomUUID());
        TowerAssignment nether = TowerAssignment.pending(LIAR, at, box, "minecraft:the_nether").markAlive(UUID.randomUUID());
        state.putArena(overworld);
        state.putArena(nether);
        assertEquals(2, state.arenasFor(LIAR).size());

        // A kill in one dimension cannot mark the other instance of the same god dead.
        state.markBossKilled(overworld.arenaId(), 100L, 1_000);
        assertFalse(state.getArena(overworld.arenaId()).orElseThrow().bossAlive());
        assertTrue(state.getArena(nether.arenaId()).orElseThrow().bossAlive());
    }

    @Test
    void aRiteArenaIsRemovedByItsVictory() {
        GodWorldState state = new GodWorldState();
        TowerAssignment rite = TowerAssignment.rite(UUID.randomUUID(), LIAR, new net.minecraft.core.BlockPos(0, 64, 0),
                new net.minecraft.world.level.levelgen.structure.BoundingBox(-8, 60, -8, 8, 74, 8),
                "minecraft:overworld", UUID.randomUUID()).markAlive(UUID.randomUUID());
        state.putArena(rite);
        state.markBossKilled(rite.arenaId(), 10L, 1_000);
        assertTrue(state.getArena(rite.arenaId()).isEmpty(), "a finished rite arena lingered");
        assertEquals(0, state.towerArenaCount(LIAR));
    }

    @Test
    void rewardClaimsAreGrantedOnceAndSurviveASave() {
        GodWorldState state = new GodWorldState();
        UUID encounter = UUID.randomUUID();
        UUID player = UUID.randomUUID();
        String id = RewardLedger.rewardId(encounter, player, "weapon");
        state.rewards().grant(id, player, LIAR, RewardLedger.Kind.WEAPON, net.minecraft.world.item.ItemStack.EMPTY, 5L);
        state.rewards().grant(id, player, LIAR, RewardLedger.Kind.WEAPON, net.minecraft.world.item.ItemStack.EMPTY, 6L);
        assertEquals(1, state.rewards().pendingFor(player).size(), "a repeated grant minted a second claim");

        GodWorldState reloaded = GodWorldState.load(state.save(new CompoundTag()));
        assertEquals(1, reloaded.rewards().pendingFor(player).size());
        reloaded.rewards().markDelivered(id, 7L);
        assertTrue(reloaded.rewards().pendingFor(player).isEmpty());
        assertTrue(reloaded.rewards().has(id), "the delivered receipt was forgotten at once");
    }

    @Test
    void schema5Release035WorldStateMigratesLosslesslyToSchema6() {
        UUID playerUuid = UUID.randomUUID();
        UUID arenaId = UUID.randomUUID();
        CompoundTag root = new CompoundTag();
        root.putInt("SchemaVersion", 5);

        // Build a valid Schema-5 state using current serializer minus 0.4.0 keys, stamped as SchemaVersion=5
        GodWorldState seed = new GodWorldState();
        TowerAssignment arena = TowerAssignment.pending(LIAR,
                new net.minecraft.core.BlockPos(120, 68, -44),
                new net.minecraft.world.level.levelgen.structure.BoundingBox(104, 60, -60, 136, 92, -28),
                "minecraft:overworld");
        seed.putArena(arena);
        seed.setProgress(playerUuid, new net.minecraft.resources.ResourceLocation("runic_gods", "aurex"), new BossProgress(3, 1));
        String rewardId = RewardLedger.rewardId(arenaId, playerUuid, "first_victory");
        seed.rewards().grant(rewardId, playerUuid, LIAR, RewardLedger.Kind.WEAPON,
                net.minecraft.world.item.ItemStack.EMPTY, 12_345L);

        CompoundTag schema5 = seed.save(new CompoundTag());
        schema5.putInt("SchemaVersion", 5);
        schema5.remove("SacredSites");
        schema5.remove("SettlementFaith");

        GodWorldState migrated = GodWorldState.load(schema5);
        assertEquals(GodWorldState.SCHEMA_VERSION, migrated.schemaVersion());
        assertEquals(6, migrated.schemaVersion());
        assertEquals(1, migrated.getAllArenas().size());
        assertEquals(3, migrated.getProgress(playerUuid, new net.minecraft.resources.ResourceLocation("runic_gods", "aurex")).kills());
        assertEquals(1, migrated.rewards().pendingFor(playerUuid).size());
        assertTrue(migrated.sacredSites().all().isEmpty());
        assertTrue(migrated.settlements().all().isEmpty());

        CompoundTag resaved = migrated.save(new CompoundTag());
        assertEquals(6, resaved.getInt("SchemaVersion"));
        assertEquals(resaved, GodWorldState.load(resaved).save(new CompoundTag()));
    }
}
