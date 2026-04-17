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
        scarData.addScar(new ScarRecord("runic_gods:aurex", 1000L, 2.0f, 0.0f, 0.0f, 0.0f, 0.0f));
        scarData.addScar(new ScarRecord("runic_gods:khelr", 2000L, 3.0f, 0.0f, 0.0f, 0.0f, 0.0f));

        assertEquals(5.0f, scarData.getTotalHealthReduction(), 0.001f);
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
        scarData.addScar(new ScarRecord("runic_gods:aurex", 1000L, 2.0f, 0.1f, 0.05f, 0.5f, 0.1f));
        scarData.addScar(new ScarRecord("runic_gods:khelr", 2000L, 3.0f, 0.2f, 0.1f, 0.3f, 0.2f));

        CompoundTag saved = scarData.save();

        ScarData loaded = new ScarData();
        loaded.load(saved);

        assertEquals(2, loaded.getScarCount());
        assertEquals(5.0f, loaded.getTotalHealthReduction(), 0.001f);
        assertEquals(0.3f, loaded.getTotalXpPenalty(), 0.001f);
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
        scarData.addScar(new ScarRecord("runic_gods:aurex", 1000L, 2.0f, 0.1f, 0.05f, 0.5f, 0.1f));

        ScarData copy = new ScarData();
        copy.copyFrom(scarData);

        assertEquals(1, copy.getScarCount());
        assertEquals(2.0f, copy.getTotalHealthReduction(), 0.001f);
        assertEquals(1000L, copy.getLastApostasyEpochMs());
    }
}
