package com.otectus.runic_gods.capability;

import com.otectus.runic_gods.offering.OfferingLedger;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Evidence credits are bounded, spent exactly, and persisted on the player; a
 * 0.2 save keeps its original record and seeds the offering ledger once.
 */
class EvidenceLedgerTest {

    @Test
    void spendingNeverTakesMoreThanWasEarned() {
        EvidenceLedger ledger = new EvidenceLedger();
        ledger.add(EvidenceLedger.Kind.CRAFTED, "minecraft:iron_pickaxe", 2);
        assertEquals(2, ledger.spend(EvidenceLedger.Kind.CRAFTED, "minecraft:iron_pickaxe", 5));
        assertEquals(0, ledger.credits(EvidenceLedger.Kind.CRAFTED, "minecraft:iron_pickaxe"));
        assertEquals(0, ledger.spend(EvidenceLedger.Kind.CRAFTED, "minecraft:iron_pickaxe", 1));
        // Kinds are separate accounts.
        ledger.add(EvidenceLedger.Kind.KILL, "minecraft:bone", 3);
        assertEquals(0, ledger.credits(EvidenceLedger.Kind.DEATHBOUND, "minecraft:bone"));
    }

    @Test
    void creditsAndItemsAreBounded() {
        EvidenceLedger ledger = new EvidenceLedger();
        ledger.add(EvidenceLedger.Kind.KILL, "minecraft:bone", 10_000);
        assertEquals(EvidenceLedger.MAX_CREDITS, ledger.credits(EvidenceLedger.Kind.KILL, "minecraft:bone"));
        for (int i = 0; i < EvidenceLedger.MAX_ITEMS; i++) {
            ledger.add(EvidenceLedger.Kind.KILL, "test:item_" + i, 1);
        }
        assertEquals(0, ledger.credits(EvidenceLedger.Kind.KILL, "minecraft:bone"),
                "the oldest item was not evicted past the bound");
        assertEquals(1, ledger.credits(EvidenceLedger.Kind.KILL, "test:item_" + (EvidenceLedger.MAX_ITEMS - 1)));
    }

    @Test
    void creditsSurviveSaveLoadAndCopy() {
        PlayerDivinityData data = new PlayerDivinityData();
        data.getEvidence().add(EvidenceLedger.Kind.DEATHBOUND, "minecraft:rotten_flesh", 4);
        PlayerDivinityData loaded = new PlayerDivinityData();
        loaded.load(data.save());
        assertEquals(4, loaded.getEvidence().credits(EvidenceLedger.Kind.DEATHBOUND, "minecraft:rotten_flesh"));

        PlayerDivinityData copy = new PlayerDivinityData();
        copy.copyFrom(loaded);
        assertEquals(4, copy.getEvidence().credits(EvidenceLedger.Kind.DEATHBOUND, "minecraft:rotten_flesh"));
    }

    @Test
    void aLegacySaveKeepsItsRecordAndSeedsTheLedgerOnce() {
        CompoundTag legacy = new CompoundTag();
        legacy.putInt("SchemaVersion", 2);
        legacy.putString("ChosenGodId", "runic_gods:viren");
        legacy.putFloat("Favor", 1234.5f);
        legacy.putString("BlessingState", "ACTIVE");
        CompoundTag history = new CompoundTag();
        ListTag entries = new ListTag();
        for (int i = 0; i < 3; i++) {
            CompoundTag entry = new CompoundTag();
            entry.putString("ItemId", "minecraft:wheat");
            entry.putLong("EpochMs", System.currentTimeMillis());
            entries.add(entry);
        }
        history.put("Entries", entries);
        legacy.put("OfferingHistory", history);

        PlayerDivinityData data = new PlayerDivinityData();
        data.load(legacy);

        CompoundTag record = data.getMigrationRecord();
        assertNotNull(record, "migrating a 0.2 save kept no record of it");
        assertEquals(2, record.getInt("FromSchema"));
        assertEquals(1234.5f, record.getFloat("Favor"), 1.0e-4f, "over-cap favor was not preserved");
        String key = OfferingLedger.key("runic_gods:viren", "item:minecraft:wheat");
        assertEquals(3.0, data.getOfferingLedger().count(key, System.currentTimeMillis(), 43_200_000L), 0.01);

        // Idempotent: loading the migrated save again neither re-records nor re-seeds.
        PlayerDivinityData again = new PlayerDivinityData();
        again.load(data.save());
        assertEquals(record.getLong("MigratedAtEpochMs"), again.getMigrationRecord().getLong("MigratedAtEpochMs"));
        assertEquals(3.0, again.getOfferingLedger().count(key, System.currentTimeMillis(), 43_200_000L), 0.01);
        assertTrue(again.getOfferingHistory().size() == 0, "the legacy history was migrated twice");
    }
}
