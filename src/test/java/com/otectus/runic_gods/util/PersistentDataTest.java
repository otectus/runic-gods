package com.otectus.runic_gods.util;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies {@link PersistentData} safely handles absent tags and null entities
 * without allocating a {@link CompoundTag}, while reading stored values accurately.
 */
class PersistentDataTest {

    @Test
    void nullEntityAndAbsentTagReturnSafeDefaults() {
        assertNull(PersistentData.peek(null));
        assertNull(PersistentData.peekRaw(() -> null));
        assertFalse(PersistentData.contains((Entity) null, "k"));
        assertFalse(PersistentData.hasUUID((Entity) null, "u"));
        assertNull(PersistentData.getUUID((Entity) null, "u"));
        assertEquals(0L, PersistentData.getLong((Entity) null, "l"));
        assertEquals(0, PersistentData.getInt((Entity) null, "i"));
        assertEquals(0f, PersistentData.getFloat((Entity) null, "f"));
        assertNull(PersistentData.peekCompound((Entity) null, "c"));
    }

    @Test
    void rawAccessorAndTagReadersReturnStoredValues() {
        UUID id = UUID.randomUUID();
        CompoundTag nested = new CompoundTag();
        nested.putString("tag", "val");
        CompoundTag tag = new CompoundTag();
        tag.putUUID("owner", id);
        tag.putLong("expire", 1234L);
        tag.putInt("count", 3);
        tag.putFloat("ratio", 0.25f);
        tag.put("sub", nested);

        assertSame(tag, PersistentData.peekRaw(() -> tag));
        assertTrue(PersistentData.contains(tag, "expire"));
        assertTrue(PersistentData.hasUUID(tag, "owner"));
        assertEquals(id, PersistentData.getUUID(tag, "owner"));
        assertEquals(1234L, PersistentData.getLong(tag, "expire"));
        assertEquals(3, PersistentData.getInt(tag, "count"));
        assertEquals(0.25f, PersistentData.getFloat(tag, "ratio"));
        assertNotNull(PersistentData.peekCompound(tag, "sub"));
        assertEquals("val", PersistentData.peekCompound(tag, "sub").getString("tag"));
        assertNull(PersistentData.peekCompound(tag, "expire"));
    }
}
