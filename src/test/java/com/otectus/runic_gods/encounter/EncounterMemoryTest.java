package com.otectus.runic_gods.encounter;

import com.otectus.runic_gods.boss.encounter.EncounterMemory;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The memory carries the positions of blocks a boss has raised, so a reload has
 * to bring them back intact - otherwise an interrupted fight leaves them behind.
 */
class EncounterMemoryTest {

    @Test
    void nbtRoundTripKeepsCountersAndPositions() {
        EncounterMemory memory = new EncounterMemory();
        memory.putInt(EncounterMemory.HIT_COUNTER, 2);
        memory.putLong(EncounterMemory.LAST_WALL_TICK, 1234L);
        memory.tempBlocks().add(new BlockPos(4, 65, -7));
        memory.tempBlocks().add(new BlockPos(-9, 70, 12));
        memory.candlePositions().add(new BlockPos(-9, 70, 12));

        CompoundTag tag = new CompoundTag();
        memory.save(tag);

        EncounterMemory restored = new EncounterMemory();
        restored.load(tag);

        assertEquals(2, restored.getInt(EncounterMemory.HIT_COUNTER));
        assertEquals(1234L, restored.getLong(EncounterMemory.LAST_WALL_TICK));
        assertEquals(memory.tempBlocks(), restored.tempBlocks());
        assertEquals(memory.candlePositions(), restored.candlePositions());
    }

    @Test
    void loadingAnEmptyTagClearsWhatWasThere() {
        EncounterMemory memory = new EncounterMemory();
        memory.putInt(EncounterMemory.HIT_COUNTER, 5);
        memory.tempBlocks().add(BlockPos.ZERO);

        memory.load(new CompoundTag());

        assertEquals(0, memory.getInt(EncounterMemory.HIT_COUNTER));
        assertTrue(memory.tempBlocks().isEmpty());
    }
}
