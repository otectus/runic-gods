package com.otectus.runic_gods.worldstate;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class TowerAssignmentTest {

    private static final BlockPos CENTER = new BlockPos(100, 64, -200);
    private static final BoundingBox BOUNDS = new BoundingBox(90, 60, -210, 110, 80, -190);
    private static final String ID = TowerAssignment.towerArenaId("minecraft:overworld", CENTER);

    /** A tower whose boss is up, which is the only shape a live record may take. */
    private static TowerAssignment alive(UUID bossUUID) {
        return new TowerAssignment(ID, TowerAssignment.Source.BATTLETOWER, "aurex", CENTER, BOUNDS,
                "minecraft:overworld", 12345L, 0L, true, bossUUID, false, null);
    }

    /** A tower whose boss is down and owes a return. */
    private static TowerAssignment dead() {
        return new TowerAssignment(ID, TowerAssignment.Source.BATTLETOWER, "aurex", CENTER, BOUNDS,
                "minecraft:overworld", 12345L, 15345L, false, null, false, null);
    }

    @Test
    void roundTrip_preservesAllFields_withBossUuid() {
        UUID uuid = UUID.fromString("00112233-4455-6677-8899-aabbccddeeff");
        TowerAssignment original = alive(uuid);

        CompoundTag tag = original.toTag();
        TowerAssignment restored = TowerAssignment.fromTag(original.godId(), tag);

        assertEquals(original.godId(), restored.godId());
        assertEquals(original.center(), restored.center());
        assertEquals(original.bounds().minX(), restored.bounds().minX());
        assertEquals(original.bounds().maxZ(), restored.bounds().maxZ());
        assertEquals(original.dimension(), restored.dimension());
        assertEquals(original.lastKilledTime(), restored.lastKilledTime());
        assertEquals(original.respawnDueTime(), restored.respawnDueTime());
        assertEquals(original.bossAlive(), restored.bossAlive());
        assertEquals(original.bossEntityUUID(), restored.bossEntityUUID());
        assertEquals(original.awaitingPlayerSpawn(), restored.awaitingPlayerSpawn());
        assertEquals(original.arenaId(), restored.arenaId());
        assertEquals(original.source(), restored.source());
    }

    @Test
    void aLegacyRecordBecomesTheTowerArenaItsAnchorNames() {
        CompoundTag tag = dead().toTag();
        tag.remove("ArenaId");
        tag.remove("Source");
        TowerAssignment migrated = TowerAssignment.fromTag("aurex", tag);
        assertEquals(TowerAssignment.towerArenaId("minecraft:overworld", CENTER), migrated.arenaId());
        assertEquals(TowerAssignment.Source.BATTLETOWER, migrated.source());
        assertTrue(migrated.respawns());
    }

    @Test
    void aRiteArenaKeepsItsSummonerAndNeverRespawns() {
        UUID summoner = UUID.randomUUID();
        TowerAssignment rite = TowerAssignment.rite(UUID.randomUUID(), "aurex", CENTER, BOUNDS,
                "minecraft:overworld", summoner).markAlive(UUID.randomUUID());
        TowerAssignment restored = TowerAssignment.fromTag(rite.arenaId(), rite.toTag());
        assertEquals(summoner, restored.summoner());
        assertEquals(TowerAssignment.Source.RITE, restored.source());
        assertFalse(restored.respawns());
        assertTrue(restored.markDead(1L, 2L).summoner().equals(summoner));
    }

    @Test
    void roundTrip_preservesADeadRecord() {
        TowerAssignment original = dead();

        TowerAssignment restored = TowerAssignment.fromTag(original.godId(), original.toTag());

        assertNull(restored.bossEntityUUID());
        assertFalse(restored.bossAlive());
        assertEquals(original.respawnDueTime(), restored.respawnDueTime());
        assertEquals(original.godId(), restored.godId());
    }

    @Test
    void cannotRepresent_aliveWithoutUuid() {
        assertThrows(IllegalArgumentException.class, () -> alive(null));
    }

    @Test
    void cannotRepresent_deadWithAStaleUuid() {
        assertThrows(IllegalArgumentException.class, () -> new TowerAssignment(
                ID, TowerAssignment.Source.BATTLETOWER, "aurex", CENTER, BOUNDS, "minecraft:overworld",
                12345L, 15345L, false, UUID.randomUUID(), false, null));
    }

    @Test
    void cannotRepresent_deadWithoutRespawnDeadline() {
        assertThrows(IllegalArgumentException.class, () -> new TowerAssignment(
                ID, TowerAssignment.Source.BATTLETOWER, "aurex", CENTER, BOUNDS, "minecraft:overworld",
                12345L, 0L, false, null, false, null));
    }

    @Test
    void pending_isDeadButAwaitingAPlayer() {
        TowerAssignment record = TowerAssignment.pending("aurex", CENTER, BOUNDS, "minecraft:overworld");

        assertFalse(record.bossAlive());
        assertNull(record.bossEntityUUID());
        assertTrue(record.awaitingPlayerSpawn());
    }

    @Test
    void markDead_clearsTheUuidAndSetsTheDeadline() {
        TowerAssignment killed = alive(UUID.randomUUID()).markDead(1_000L, 73_000L);

        assertFalse(killed.bossAlive());
        assertNull(killed.bossEntityUUID());
        assertFalse(killed.awaitingPlayerSpawn());
        assertEquals(1_000L, killed.lastKilledTime());
        assertEquals(73_000L, killed.respawnDueTime());
    }

    @Test
    void markAlive_takesTheEntityIdAndDropsTheTimer() {
        UUID newUUID = UUID.randomUUID();

        TowerAssignment spawned = dead().markAlive(newUUID);

        assertTrue(spawned.bossAlive());
        assertEquals(newUUID, spawned.bossEntityUUID());
        assertEquals(0L, spawned.respawnDueTime());
        assertFalse(spawned.awaitingPlayerSpawn());
    }

    @Test
    void markAlive_refusesANullEntityId() {
        assertThrows(IllegalArgumentException.class, () -> dead().markAlive(null));
    }

    @Test
    void repaired_turnsAliveWithoutUuidIntoAnAwaitingRecord() {
        TowerAssignment repaired = TowerAssignment.repaired("aurex", CENTER, BOUNDS,
                "minecraft:overworld", 1L, 0L, true, null, false);

        assertFalse(repaired.bossAlive());
        assertNull(repaired.bossEntityUUID());
        assertTrue(repaired.awaitingPlayerSpawn());
    }

    @Test
    void repaired_dropsAStaleUuidFromADeadRecord() {
        TowerAssignment repaired = TowerAssignment.repaired("aurex", CENTER, BOUNDS,
                "minecraft:overworld", 1L, 500L, false, UUID.randomUUID(), false);

        assertFalse(repaired.bossAlive());
        assertNull(repaired.bossEntityUUID());
        assertEquals(500L, repaired.respawnDueTime());
    }

    @Test
    void repaired_isIdempotent() {
        TowerAssignment once = TowerAssignment.repaired("aurex", CENTER, BOUNDS,
                "minecraft:overworld", 1L, 0L, true, null, false);
        TowerAssignment twice = TowerAssignment.repaired(once.godId(), once.center(), once.bounds(),
                once.dimension(), once.lastKilledTime(), once.respawnDueTime(), once.bossAlive(),
                once.bossEntityUUID(), once.awaitingPlayerSpawn());

        assertEquals(once, twice);
    }

    @Test
    void withAwaitingPlayerSpawn_onlyAppliesToADeadRecord() {
        TowerAssignment waiting = dead().withAwaitingPlayerSpawn(true);
        assertTrue(waiting.awaitingPlayerSpawn());
        assertFalse(waiting.bossAlive());

        TowerAssignment live = alive(UUID.randomUUID());
        assertSame(live, live.withAwaitingPlayerSpawn(true));
    }
}
