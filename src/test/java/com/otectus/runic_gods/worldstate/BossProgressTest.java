package com.otectus.runic_gods.worldstate;

import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Covers the per-player boss progress record and the {@code PlayerProgress}
 * list encoding. Pure NBT, so no Minecraft bootstrap is needed.
 */
class BossProgressTest {

    private static final UUID PLAYER = UUID.fromString("11111111-2222-3333-4444-555555555555");
    private static final String AUREX = "runic_gods:aurex";

    @Test
    void recordRoundTripsThroughNbt() {
        BossProgress original = new BossProgress(4, 2);
        BossProgress loaded = BossProgress.fromTag(original.toTag());
        assertEquals(original, loaded);
    }

    @Test
    void absentKeysReadAsZero() {
        assertEquals(BossProgress.NONE, BossProgress.fromTag(new CompoundTag()));
        assertEquals(BossProgress.NONE, BossProgress.fromTag(null));
    }

    @Test
    void arithmeticMatchesTheDropRules() {
        BossProgress progress = BossProgress.NONE;

        progress = progress.withKill();
        assertEquals(new BossProgress(1, 0), progress);

        progress = progress.withMiss().withMiss();
        assertEquals(new BossProgress(1, 2), progress);

        progress = progress.withKill();
        assertEquals(new BossProgress(2, 2), progress, "a kill must not clear pity");

        progress = progress.withWeaponDropped();
        assertEquals(new BossProgress(2, 0), progress, "a drop must clear pity, not kills");
    }

    @Test
    void playerProgressListRoundTrips() {
        Map<UUID, Map<String, BossProgress>> progress = new HashMap<>();
        progress.put(PLAYER, new HashMap<>(Map.of(
                AUREX, new BossProgress(3, 1),
                "runic_gods:viren", new BossProgress(1, 0))));

        CompoundTag root = new CompoundTag();
        root.put(GodWorldState.PLAYER_PROGRESS_KEY, GodWorldState.savePlayerProgress(progress));

        Map<UUID, Map<String, BossProgress>> loaded = GodWorldState.loadPlayerProgress(root);
        assertEquals(progress, loaded);
    }

    @Test
    void missingPlayerProgressKeyLoadsEmpty() {
        assertTrue(GodWorldState.loadPlayerProgress(new CompoundTag()).isEmpty());
        assertTrue(GodWorldState.loadPlayerProgress(null).isEmpty());
    }

    @Test
    void emptyPerPlayerMapIsNotWritten() {
        Map<UUID, Map<String, BossProgress>> progress = new HashMap<>();
        progress.put(PLAYER, new HashMap<>());
        assertEquals(0, GodWorldState.savePlayerProgress(progress).size());
    }
}
