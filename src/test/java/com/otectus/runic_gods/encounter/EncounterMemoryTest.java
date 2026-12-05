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
    void hazardsRoundTripAndResetCannotLeaveDelayedDamage() {
        EncounterMemory memory = new EncounterMemory();
        java.util.UUID hazard = java.util.UUID.randomUUID();
        memory.hazards().add(hazard);
        memory.marks(EncounterMemory.ECHOES).add(new EncounterMemory.TimedMark(
                net.minecraft.world.phys.Vec3.ZERO, 100));
        CompoundTag tag = new CompoundTag();
        memory.save(tag);
        EncounterMemory restored = new EncounterMemory();
        restored.load(tag);
        assertEquals(java.util.List.of(hazard), restored.hazards());
        restored.clear();
        assertTrue(restored.hazards().isEmpty());
        assertTrue(restored.marks(EncounterMemory.ECHOES).isEmpty());
    }

    @Test
    void malformedSavedMarksAreBoundedAndNonfinitePositionsAreDropped() {
        CompoundTag tag = new CompoundTag();
        CompoundTag memory = new CompoundTag();
        net.minecraft.nbt.ListTag marks = new net.minecraft.nbt.ListTag();
        for (int i = 0; i < 1000; i++) {
            CompoundTag mark = new CompoundTag();
            mark.putString("Key", EncounterMemory.ORBS);
            mark.putDouble("X", i == 0 ? Double.NaN : i);
            marks.add(mark);
        }
        memory.put("Marks", marks);
        tag.put("EncounterMemory", memory);
        EncounterMemory restored = new EncounterMemory();
        restored.load(tag);
        assertEquals(255, restored.marks(EncounterMemory.ORBS).size());
    }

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
