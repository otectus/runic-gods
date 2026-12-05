package com.otectus.runic_gods.offering;

import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class OfferingHistoryTest {

    private OfferingHistory history;

    @BeforeEach
    void setUp() {
        history = new OfferingHistory();
    }

    @Test
    void record_addsEntry() {
        history.record("minecraft:diamond");
        assertEquals(1, history.size());
    }

    @Test
    void record_capsAtMaxEntries() {
        for (int i = 0; i < 60; i++) {
            history.record("minecraft:item_" + i);
        }
        // MAX_ENTRIES is 50
        assertTrue(history.size() <= 50);
    }

    @Test
    void pruneOld_removesExpiredEntries() {
        // Directly add old entries via save/load to control timestamps
        CompoundTag tag = new CompoundTag();
        net.minecraft.nbt.ListTag list = new net.minecraft.nbt.ListTag();

        // Add an entry from 48 hours ago (should be pruned with 24h window)
        CompoundTag oldEntry = new CompoundTag();
        oldEntry.putString("ItemId", "minecraft:old_item");
        oldEntry.putLong("EpochMs", System.currentTimeMillis() - 48 * 3_600_000L);
        list.add(oldEntry);

        // Add a recent entry (should survive)
        CompoundTag recentEntry = new CompoundTag();
        recentEntry.putString("ItemId", "minecraft:new_item");
        recentEntry.putLong("EpochMs", System.currentTimeMillis());
        list.add(recentEntry);

        tag.put("Entries", list);
        history.load(tag); // load() now calls pruneOld

        // Old entry should have been pruned during load
        assertEquals(1, history.size());
    }

    @Test
    void clear_removesAll() {
        history.record("minecraft:diamond");
        history.record("minecraft:gold_ingot");
        assertEquals(2, history.size());

        history.clear();
        assertEquals(0, history.size());
    }

    @Test
    void saveAndLoad_roundTrip() {
        history.record("minecraft:diamond");
        history.record("minecraft:gold_ingot");

        CompoundTag saved = history.save();

        OfferingHistory loaded = new OfferingHistory();
        loaded.load(saved);

        assertEquals(2, loaded.size());
    }

    @Test
    void fromTag_createsNewInstance() {
        history.record("minecraft:diamond");
        CompoundTag tag = history.save();

        OfferingHistory restored = OfferingHistory.fromTag(tag);
        assertEquals(1, restored.size());
    }

    @Test
    void emptyHistory_hasZeroSize() {
        assertEquals(0, history.size());
    }
}
