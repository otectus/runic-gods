package com.otectus.runic_gods.capability;

import com.otectus.runic_gods.capability.ScarData.ScarRecord;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ScarDataTest {

    private ScarData scarData;

    @BeforeEach
    void setUp() {
        scarData = new ScarData();
    }

    @Test
    void addScar_incrementsCount() {
        assertEquals(0, scarData.getScarCount());

        scarData.addScar(new ScarRecord("runic_gods:aurex", 1000L, 2.0f, 0.1f, 0.05f, 0.5f, 0.1f));
        assertEquals(1, scarData.getScarCount());

        scarData.addScar(new ScarRecord("runic_gods:khelr", 2000L, 1.0f, 0.2f, 0.1f, 0.3f, 0.2f));
        assertEquals(2, scarData.getScarCount());
    }

    @Test
    void getTotalHealthReduction_sumsPenalties() {
        scarData.addScar(new ScarRecord("runic_gods:aurex", 1000L, 0.05f, 0.0f, 0.0f, 0.0f, 0.0f));
        scarData.addScar(new ScarRecord("runic_gods:khelr", 2000L, 0.15f, 0.0f, 0.0f, 0.0f, 0.0f));

        assertEquals(0.2f, scarData.getTotalHealthReduction(), 0.001f);
    }

    @Test
    void everyTotalIsBounded() {
        for (int i = 0; i < 40; i++) {
            scarData.addScar(new ScarRecord("runic_gods:aurex", i, 0.1f, 0.1f, 0.1f, 0.5f, 0.1f));
        }

        assertEquals(ScarData.MAX_HEALTH_REDUCTION, scarData.getTotalHealthReduction(), 0.001f);
        assertEquals(ScarData.MAX_XP_PENALTY, scarData.getTotalXpPenalty(), 0.001f);
        assertEquals(ScarData.MAX_DEATH_PENALTY, scarData.getTotalDeathPenalty(), 0.001f);
        assertEquals(ScarData.MAX_LUCK_REDUCTION, scarData.getTotalLuckReduction(), 0.001f);
        assertEquals(ScarData.MAX_DURABILITY_PENALTY, scarData.getTotalDurabilityPenalty(), 0.001f);
    }

    @Test
    void aCleansedScarStaysAsAMarkButCostsNothing() {
        scarData.addScar(new ScarRecord("runic_gods:aurex", 1000L, 0.05f, 0.1f, 0.1f, 0.05f, 0.1f));
        scarData.addScar(new ScarRecord("runic_gods:khelr", 2000L, 0.1f, 0.2f, 0.1f, 0.05f, 0.1f));

        ScarRecord cleansed = scarData.cleanseMostRecent();

        assertNotNull(cleansed);
        assertEquals("runic_gods:khelr", cleansed.sourceGodId());
        assertFalse(cleansed.active());
        assertEquals(2, scarData.getScarCount(), "the mark remains");
        assertEquals(1, scarData.getActiveScarCount());
        assertEquals(0.05f, scarData.getTotalHealthReduction(), 0.001f);
        assertEquals(0.1f, scarData.getTotalXpPenalty(), 0.001f);

        scarData.cleanseMostRecent();
        assertNull(scarData.cleanseMostRecent(), "nothing active is left to cleanse");
        assertEquals(0.0f, scarData.getTotalHealthReduction(), 0.001f);
    }

    @Test
    void aReturnCleansesOnlyThatGodsScarsWhateverTheirIdShape() {
        scarData.addScar(new ScarRecord("aurex", 1000L, 0.05f, 0f, 0f, 0f, 0f));
        scarData.addScar(new ScarRecord("runic_gods:aurex", 2000L, 0.05f, 0f, 0f, 0f, 0f));
        scarData.addScar(new ScarRecord("runic_gods:khelr", 3000L, 0.05f, 0f, 0f, 0f, 0f));

        assertEquals(2, scarData.cleanseFrom("runic_gods:aurex"));
        assertEquals(1, scarData.getActiveScarCount());
        assertEquals("runic_gods:khelr", scarData.getScars().stream().filter(ScarRecord::active)
                .findFirst().orElseThrow().sourceGodId());
    }

    @Test
    void aCorruptScarLoadsHarmless() {
        CompoundTag tag = new CompoundTag();
        net.minecraft.nbt.ListTag list = new net.minecraft.nbt.ListTag();
        CompoundTag bad = new ScarRecord("runic_gods:aurex", 1000L, 0.05f, 0f, 0f, 0f, 0f).save();
        bad.putFloat("HealthReduction", Float.NaN);
        bad.putFloat("XpPenalty", -4f);
        list.add(bad);
        tag.put("Scars", list);

        ScarData loaded = new ScarData();
        loaded.load(tag);

        assertEquals(1, loaded.getScarCount());
        assertEquals(0.0f, loaded.getTotalHealthReduction(), 0.001f);
        assertEquals(0.0f, loaded.getTotalXpPenalty(), 0.001f);
    }

    @Test
    void atonementProgressSurvivesASave() {
        scarData.addScar(new ScarRecord("runic_gods:aurex", 1000L, 0.05f, 0f, 0f, 0f, 0f));
        scarData.setAtonementProgress(2);

        ScarData loaded = new ScarData();
        loaded.load(scarData.save());

        assertEquals(2, loaded.getAtonementProgress());
    }

    @Test
    void getTotalXpPenalty_sumsPenalties() {
        scarData.addScar(new ScarRecord("a", 1000L, 0f, 0.1f, 0f, 0f, 0f));
        scarData.addScar(new ScarRecord("b", 2000L, 0f, 0.25f, 0f, 0f, 0f));

        assertEquals(0.35f, scarData.getTotalXpPenalty(), 0.001f);
    }

    @Test
    void getTotalDeathPenalty_sumsPenalties() {
        scarData.addScar(new ScarRecord("a", 1000L, 0f, 0f, 0.05f, 0f, 0f));
        scarData.addScar(new ScarRecord("b", 2000L, 0f, 0f, 0.10f, 0f, 0f));

        assertEquals(0.15f, scarData.getTotalDeathPenalty(), 0.001f);
    }

    @Test
    void getTotalLuckReduction_sumsPenalties() {
        scarData.addScar(new ScarRecord("a", 1000L, 0f, 0f, 0f, 0.5f, 0f));
        scarData.addScar(new ScarRecord("b", 2000L, 0f, 0f, 0f, 0.3f, 0f));

        assertEquals(0.8f, scarData.getTotalLuckReduction(), 0.001f);
    }

    @Test
    void getTotalDurabilityPenalty_sumsPenalties() {
        scarData.addScar(new ScarRecord("a", 1000L, 0f, 0f, 0f, 0f, 0.1f));
        scarData.addScar(new ScarRecord("b", 2000L, 0f, 0f, 0f, 0f, 0.2f));

        assertEquals(0.3f, scarData.getTotalDurabilityPenalty(), 0.001f);
    }

    @Test
    void clear_removesAllScars() {
        scarData.addScar(new ScarRecord("a", 1000L, 2.0f, 0.1f, 0.05f, 0.5f, 0.1f));
        scarData.addScar(new ScarRecord("b", 2000L, 1.0f, 0.2f, 0.1f, 0.3f, 0.2f));
        assertEquals(2, scarData.getScarCount());

        scarData.clear();
        assertEquals(0, scarData.getScarCount());
        assertEquals(0L, scarData.getLastApostasyEpochMs());
        assertEquals(0.0f, scarData.getTotalHealthReduction(), 0.001f);
    }

    @Test
    void getLastApostasyEpochMs_tracksLatestScar() {
        scarData.addScar(new ScarRecord("a", 1000L, 0f, 0f, 0f, 0f, 0f));
        assertEquals(1000L, scarData.getLastApostasyEpochMs());

        scarData.addScar(new ScarRecord("b", 5000L, 0f, 0f, 0f, 0f, 0f));
        assertEquals(5000L, scarData.getLastApostasyEpochMs());
    }

    @Test
    void saveAndLoad_roundTrip() {
        scarData.addScar(new ScarRecord("runic_gods:aurex", 1000L, 0.05f, 0.1f, 0.05f, 0.5f, 0.1f));
        scarData.addScar(new ScarRecord("runic_gods:khelr", 2000L, 0.1f, 0.2f, 0.1f, 0.3f, 0.2f));
        scarData.cleanseMostRecent();

        CompoundTag saved = scarData.save();

        ScarData loaded = new ScarData();
        loaded.load(saved);

        assertEquals(2, loaded.getScarCount());
        assertEquals(1, loaded.getActiveScarCount(), "the cleansed state is part of the record");
        assertEquals(0.05f, loaded.getTotalHealthReduction(), 0.001f);
        assertEquals(0.1f, loaded.getTotalXpPenalty(), 0.001f);
        assertEquals(2000L, loaded.getLastApostasyEpochMs());

        var scars = loaded.getScars();
        assertEquals("runic_gods:aurex", scars.get(0).sourceGodId());
        assertEquals("runic_gods:khelr", scars.get(1).sourceGodId());
    }

    @Test
    void emptyData_returnsZeros() {
        assertEquals(0, scarData.getScarCount());
        assertEquals(0.0f, scarData.getTotalHealthReduction(), 0.001f);
        assertEquals(0.0f, scarData.getTotalXpPenalty(), 0.001f);
        assertEquals(0.0f, scarData.getTotalDeathPenalty(), 0.001f);
        assertEquals(0.0f, scarData.getTotalLuckReduction(), 0.001f);
        assertEquals(0.0f, scarData.getTotalDurabilityPenalty(), 0.001f);
        assertEquals(0L, scarData.getLastApostasyEpochMs());
        assertTrue(scarData.getScars().isEmpty());
    }

    @Test
    void getScars_returnsImmutableCopy() {
        scarData.addScar(new ScarRecord("a", 1000L, 1.0f, 0f, 0f, 0f, 0f));
        var scars = scarData.getScars();

        assertThrows(UnsupportedOperationException.class, () ->
                scars.add(new ScarRecord("b", 2000L, 0f, 0f, 0f, 0f, 0f)));
    }

    @Test
    void copyFrom_duplicatesData() {
        scarData.addScar(new ScarRecord("runic_gods:aurex", 1000L, 0.2f, 0.1f, 0.05f, 0.5f, 0.1f));

        ScarData copy = new ScarData();
        copy.copyFrom(scarData);

        assertEquals(1, copy.getScarCount());
        assertEquals(0.2f, copy.getTotalHealthReduction(), 0.001f);
        assertEquals(1000L, copy.getLastApostasyEpochMs());
    }
}
