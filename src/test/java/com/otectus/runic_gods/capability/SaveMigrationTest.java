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

    /** Full 0.3.5 Schema-3 player divinity payload covering favor, mastery, vows, scars, cooldowns, and offerings. */
    private static CompoundTag schema3Release035Tag() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("SchemaVersion", 3);
        tag.putString("ChosenGodId", "runic_gods:aurex");
        tag.putFloat("Favor", 640.25f);
        tag.putLong("LastPrayerEpochMs", 1_760_000_000_000L);
        tag.putLong("LastOfferingEpochMs", 1_760_000_050_000L);
        tag.putLong("LastFavorUpdateMs", 1_760_000_100_000L);
        tag.putLong("LastSettledEpochMs", 1_760_000_100_000L);
        tag.putString("BlessingState", "ACTIVE");
        tag.putString("CurrentTier", "EXALTED");
        tag.putLong("ApostasyCooldownEndMs", 0L);
        tag.putLong("LatentCurseEndMs", 0L);

        CompoundTag scars = new CompoundTag();
        net.minecraft.nbt.ListTag scarList = new net.minecraft.nbt.ListTag();
        CompoundTag scarRec = new CompoundTag();
        scarRec.putString("SourceGod", "runic_gods:mortyss");
        scarRec.putLong("Timestamp", 1_750_000_000_000L);
        scarRec.putFloat("HealthReduction", 0.15f);
        scarRec.putFloat("Severity", 1.0f);
        scarRec.putBoolean("Active", true);
        scarList.add(scarRec);
        scars.put("Scars", scarList);
        scars.putLong("LastApostasy", 1_750_000_000_000L);
        tag.put("ScarData", scars);

        CompoundTag cooldowns = new CompoundTag();
        cooldowns.putLong("runic_gods:aurex|devout_forge", 95_000L);
        tag.put("MonumentCooldowns", cooldowns);

        CompoundTag devotion = new CompoundTag();
        CompoundTag masteryRoot = new CompoundTag();
        CompoundTag aurexMastery = new CompoundTag();
        aurexMastery.putBoolean("Feat", true);
        aurexMastery.putLong("FeatAt", 1_759_999_000_000L);
        aurexMastery.putInt("VowsKept", 2);
        masteryRoot.put("runic_gods:aurex", aurexMastery);
        devotion.put("Mastery", masteryRoot);
        tag.put("Devotion", devotion);

        CompoundTag home = new CompoundTag();
        home.putUUID("Id", java.util.UUID.fromString("aaaaaaaa-1111-2222-3333-bbbbbbbbbbbb"));
        home.putString("Dim", "minecraft:overworld");
        home.putInt("X", 128);
        home.putInt("Y", 72);
        home.putInt("Z", -64);
        tag.put("HomeMonument", home);
        return tag;
    }

    @Test
    void schema3Release035MigratesLosslesslyTo040AndInitializesLivingPantheonFields() {
        PlayerDivinityData data = new PlayerDivinityData();
        data.load(schema3Release035Tag());

        assertEquals(3, data.getLoadedSchema());
        assertEquals("runic_gods:aurex", data.getChosenGodId());
        assertEquals(640.25f, data.getFavor(), 0.001f);
        assertEquals(BlessingState.ACTIVE, data.getBlessingState());
        assertEquals(DivineTier.EXALTED, data.getCurrentTier());
        assertEquals(1, data.getScarData().getScarCount());
        assertEquals(0.15f, data.getScarData().getTotalHealthReduction(), 0.001f);
        assertEquals(95_000L, data.getMonumentCooldownEndTick("runic_gods:aurex|devout_forge"));
        assertNotNull(data.getDevotion().peekMastery("runic_gods:aurex"));
        assertTrue(data.getDevotion().peekMastery("runic_gods:aurex").feat());
        assertEquals(2, data.getDevotion().peekMastery("runic_gods:aurex").vowsKept());
        assertNotNull(data.getHomeMonument());
        assertEquals(128, data.getHomeMonument().pos().getX());

        // Living Pantheon 0.4.0 sub-records initialize cleanly without null/crash
        assertEquals(0, data.getPilgrimages().discoveredCount());
        assertFalse(data.getQuests().hasActiveQuest());
        assertNull(data.getOmens().activeOmenId());
        assertEquals(0, data.getAttunements().tier("runic_gods:aurex"));

        // Save produces clean round-trip preserving both legacy and 0.4.0 structures
        CompoundTag saved = data.save();
        PlayerDivinityData reloaded = new PlayerDivinityData();
        reloaded.load(saved);
        assertEquals(saved, reloaded.save());
    }
}
