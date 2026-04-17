package com.otectus.runic_gods.worldstate;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class TowerAssignmentTest {

    private static TowerAssignment sample(UUID bossUUID) {
        return new TowerAssignment(
                "aurex",
                new BlockPos(100, 64, -200),
                new BoundingBox(90, 60, -210, 110, 80, -190),
                "minecraft:overworld",
                12345L,
                15345L,
                true,
                bossUUID,
                false
        );
    }

    @Test
    void roundTrip_preservesAllFields_withBossUuid() {
        UUID uuid = UUID.fromString("00112233-4455-6677-8899-aabbccddeeff");
        TowerAssignment original = sample(uuid);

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
    }

    @Test
    void roundTrip_handlesNullBossUuid() {
        TowerAssignment original = sample(null);

        CompoundTag tag = original.toTag();
        TowerAssignment restored = TowerAssignment.fromTag(original.godId(), tag);

        assertNull(restored.bossEntityUUID());
        assertEquals(original.godId(), restored.godId());
        assertEquals(original.bossAlive(), restored.bossAlive());
    }

    @Test
    void withBossKilled_resetsAliveAndUuid() {
        TowerAssignment original = sample(UUID.randomUUID());

        TowerAssignment killed = original.withBossKilled(1_000L, 72_000);

        assertFalse(killed.bossAlive());
        assertNull(killed.bossEntityUUID());
        assertFalse(killed.awaitingPlayerSpawn());
        assertEquals(1_000L, killed.lastKilledTime());
        assertEquals(73_000L, killed.respawnDueTime());
        assertEquals(original.godId(), killed.godId());
        assertEquals(original.center(), killed.center());
    }

    @Test
    void withBossSpawned_marksAliveWithUuid() {
        TowerAssignment killed = sample(null).withBossKilled(500L, 10_000);
        UUID newUUID = UUID.randomUUID();

        TowerAssignment spawned = killed.withBossSpawned(newUUID);

        assertTrue(spawned.bossAlive());
        assertEquals(newUUID, spawned.bossEntityUUID());
        assertEquals(0L, spawned.respawnDueTime());
    }

    @Test
    void withBossAlive_false_clearsUuid() {
        TowerAssignment original = sample(UUID.randomUUID());

        TowerAssignment dead = original.withBossAlive(false);

        assertFalse(dead.bossAlive());
        assertNull(dead.bossEntityUUID());
    }

    @Test
    void withBossAlive_true_preservesUuid() {
        UUID uuid = UUID.randomUUID();
        TowerAssignment original = sample(uuid);

        TowerAssignment still = original.withBossAlive(true);

        assertTrue(still.bossAlive());
        assertEquals(uuid, still.bossEntityUUID());
    }

    @Test
    void withAwaitingPlayerSpawn_togglesOnlyThatFlag() {
        TowerAssignment original = sample(UUID.randomUUID());

        TowerAssignment waiting = original.withAwaitingPlayerSpawn(true);

        assertTrue(waiting.awaitingPlayerSpawn());
        assertEquals(original.bossAlive(), waiting.bossAlive());
        assertEquals(original.bossEntityUUID(), waiting.bossEntityUUID());
    }
}
