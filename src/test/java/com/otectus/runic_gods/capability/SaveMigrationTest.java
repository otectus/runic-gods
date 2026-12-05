package com.otectus.runic_gods.capability;

import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A player capability written by the previous release must still load.
 *
 * The fixture is built by hand rather than captured from a live world: the exact
 * key set is what PlayerDivinityData.save wrote, and a hand-built tag is
 * reproducible in CI where launching the game is not.
 */
class SaveMigrationTest {

    /** Exactly the keys the previous release wrote — note the absent SchemaVersion. */
    private static CompoundTag legacyTag() {
        CompoundTag tag = new CompoundTag();
        tag.putString("ChosenGodId", "runic_gods:viren");
        tag.putFloat("Favor", 1234.5f);
        tag.putLong("LastPrayerEpochMs", 1_700_000_000_000L);
        tag.putLong("LastOfferingEpochMs", 1_700_000_100_000L);
        tag.putLong("LastFavorUpdateMs", 1_700_000_200_000L);
        tag.putString("BlessingState", "ACTIVE");
        tag.putString("CurrentTier", "ASCENDANT");
        tag.putLong("ApostasyCooldownEndMs", 1_700_000_300_000L);
        tag.putLong("LatentCurseEndMs", 1_700_000_400_000L);
        tag.put("OfferingHistory", new CompoundTag());
        tag.put("ScarData", new CompoundTag());
        tag.putString("LastAbandonedGodId", "runic_gods:mortyss");
        tag.putBoolean("InApostasyTrial", true);
        tag.putInt("CurrentTrialPhase", 2);
        tag.putLong("TrialPhaseStartMs", 1_700_000_500_000L);
        tag.putString("ApostasyMonumentDim", "minecraft:overworld");
        tag.putInt("ApostasyMonumentX", 100);
        tag.putInt("ApostasyMonumentY", 64);
        tag.putInt("ApostasyMonumentZ", -200);
        return tag;
    }

    @Test
    void legacyTagHasNoSchemaVersionKey() {
        assertFalse(legacyTag().contains("SchemaVersion"),
                "the fixture must model the pre-versioned save format");
    }

    @Test
    void everyFieldSurvivesALoad() {
        PlayerDivinityData data = new PlayerDivinityData();
        data.load(legacyTag());

        assertEquals("runic_gods:viren", data.getChosenGodId());
        assertEquals(1234.5f, data.getFavor(), 0.0001f);
        assertEquals(1_700_000_000_000L, data.getLastPrayerEpochMs());
        assertEquals(1_700_000_100_000L, data.getLastOfferingEpochMs());
        assertEquals(BlessingState.ACTIVE, data.getBlessingState());
        assertEquals(DivineTier.ASCENDANT, data.getCurrentTier());
        assertEquals(1_700_000_300_000L, data.getApostasyCooldownEndMs());
        assertEquals(1_700_000_400_000L, data.getLatentCurseEndMs());
        assertEquals("runic_gods:mortyss", data.getLastAbandonedGodId());
        assertTrue(data.isInApostasyTrial());
        assertEquals(2, data.getCurrentTrialPhase());
        assertEquals(1_700_000_500_000L, data.getTrialPhaseStartMs());
    }

    @Test
    void saveThenReloadIsIdempotent() {
        PlayerDivinityData first = new PlayerDivinityData();
        first.load(legacyTag());
        CompoundTag written = first.save();

        PlayerDivinityData second = new PlayerDivinityData();
        second.load(written);
        CompoundTag rewritten = second.save();

        assertEquals(written, rewritten, "a load/save round trip must be a fixed point");
    }

    @Test
    void writtenTagCarriesEveryLegacyKey() {
        PlayerDivinityData data = new PlayerDivinityData();
        data.load(legacyTag());
        CompoundTag written = data.save();

        for (String key : legacyTag().getAllKeys()) {
            assertTrue(written.contains(key), "save() dropped legacy key " + key);
        }
    }

    @Test
    void anEmptyTagLoadsToDefaultsWithoutThrowing() {
        PlayerDivinityData data = new PlayerDivinityData();
        assertDoesNotThrow(() -> data.load(new CompoundTag()));
        assertNull(data.getChosenGodId());
        assertEquals(BlessingState.UNBOUND, data.getBlessingState());
        assertEquals(DivineTier.NONE, data.getCurrentTier());
    }
}
