package com.otectus.runic_gods.effect;

import com.otectus.runic_gods.capability.PlayerDivinityData;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Whose effect is whose. The ledger's decisions are tested on the keys rather
 * than on a live player: applying an effect to a {@code ServerPlayer} needs a
 * connection this layer has no business owning, and every removal decision is
 * made here anyway.
 *
 * The rule under test is one sentence: an effect this mod never applied is
 * never removed, no matter which cleanup runs.
 */
class OwnedEffectLedgerTest {

    private static final String SPEED = "minecraft:speed";
    private static final String HASTE = "minecraft:haste";
    private static final String WEAKNESS = "minecraft:weakness";

    private static Set<String> keys() {
        return new LinkedHashSet<>();
    }

    @Test
    void anEffectTheModNeverAppliedIsNeverRemoved() {
        Set<String> keys = keys();
        // The player drank a speed potion; the beacon is giving haste.
        assertFalse(OwnedEffectLedger.isOwnedKey(keys, SPEED));
        assertFalse(OwnedEffectLedger.releaseKey(keys, OwnedEffectLedger.SOURCE_TIER, SPEED),
                "a tier change tried to remove a potion the player drank");
        assertFalse(OwnedEffectLedger.releaseKey(keys, OwnedEffectLedger.SOURCE_CURSE, HASTE),
                "apostasy tried to remove the beacon's haste");
        assertTrue(OwnedEffectLedger.releaseSource(keys, OwnedEffectLedger.SOURCE_TIER).isEmpty());
        assertTrue(OwnedEffectLedger.releaseEverySource(keys).isEmpty());
    }

    @Test
    void aTierChangeRemovesOnlyWhatTheTierApplied() {
        Set<String> keys = keys();
        OwnedEffectLedger.recordKey(keys, OwnedEffectLedger.SOURCE_TIER, SPEED);
        OwnedEffectLedger.recordKey(keys, OwnedEffectLedger.SOURCE_CURSE, WEAKNESS);

        assertEquals(Set.of(SPEED), OwnedEffectLedger.releaseSource(keys, OwnedEffectLedger.SOURCE_TIER));
        assertTrue(OwnedEffectLedger.isOwnedKey(keys, WEAKNESS),
                "reconciliation dropped the curse's claim along with the tier's");
        assertFalse(OwnedEffectLedger.isOwnedKey(keys, SPEED));
    }

    @Test
    void anEffectTwoSourcesHoldSurvivesTheFirstRelease() {
        Set<String> keys = keys();
        OwnedEffectLedger.recordKey(keys, OwnedEffectLedger.SOURCE_TIER, SPEED);
        OwnedEffectLedger.recordKey(keys, OwnedEffectLedger.SOURCE_TRIAL, SPEED);

        assertFalse(OwnedEffectLedger.releaseKey(keys, OwnedEffectLedger.SOURCE_TIER, SPEED),
                "the trial still holds this effect");
        assertTrue(OwnedEffectLedger.releaseKey(keys, OwnedEffectLedger.SOURCE_TRIAL, SPEED));
        assertFalse(OwnedEffectLedger.isOwnedKey(keys, SPEED));
    }

    @Test
    void apostasyReleasesEveryClaimOfOursAndNoOthers() {
        Set<String> keys = keys();
        OwnedEffectLedger.recordKey(keys, OwnedEffectLedger.SOURCE_TIER, SPEED);
        OwnedEffectLedger.recordKey(keys, OwnedEffectLedger.SOURCE_CURSE, WEAKNESS);

        Set<String> removed = OwnedEffectLedger.releaseEverySource(keys);

        assertEquals(Set.of(SPEED, WEAKNESS), removed);
        assertTrue(keys.isEmpty());
        assertFalse(OwnedEffectLedger.isOwnedKey(keys, HASTE),
                "the beacon's haste was never ours to release");
    }

    /** Ownership has to outlive the process, or a restart orphans every infinite effect. */
    @Test
    void ownershipSurvivesASaveAndLoad() {
        PlayerDivinityData data = new PlayerDivinityData();
        OwnedEffectLedger.recordKey(data.getOwnedEffectKeys(), OwnedEffectLedger.SOURCE_TIER, SPEED);

        CompoundTag saved = data.save();
        PlayerDivinityData reloaded = new PlayerDivinityData();
        reloaded.load(saved);

        assertTrue(OwnedEffectLedger.isOwnedKey(reloaded.getOwnedEffectKeys(), SPEED),
                "a tier effect written before the restart is no longer known to be ours");
        assertFalse(OwnedEffectLedger.isOwnedKey(reloaded.getOwnedEffectKeys(), HASTE));
    }

    /** A death clone carries the claims, so the respawned player reconciles cleanly. */
    @Test
    void ownershipSurvivesADeathClone() {
        PlayerDivinityData original = new PlayerDivinityData();
        OwnedEffectLedger.recordKey(original.getOwnedEffectKeys(), OwnedEffectLedger.SOURCE_CURSE, WEAKNESS);

        PlayerDivinityData respawned = new PlayerDivinityData();
        respawned.copyFrom(original);

        assertTrue(OwnedEffectLedger.isOwnedKey(respawned.getOwnedEffectKeys(), WEAKNESS));
    }
}
