package com.otectus.runic_gods.boss.encounter;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The scratch space an ability profile keeps across ticks. The profiles are
 * stateless singletons shared by every boss of a domain, so anything per-fight
 * lives here, on the controller, and is saved with the boss - the temporary
 * blocks in particular, which have to be sweepable after a reload.
 */
public class EncounterMemory {

    /** Game time of the last wall Aurex raised. */
    public static final String LAST_WALL_TICK = "last_wall_tick";
    /** Game time of the last anchor pulse. */
    public static final String LAST_PULSE_TICK = "last_pulse_tick";
    /** Game time of the last anchor-to-anchor beam sweep. */
    public static final String LAST_BEAM_TICK = "last_beam_tick";
    /** Set when a rule has queued an action for the next selection window. */
    public static final String PENDING_ACTION = "pending_action";
    /** Game time of the last candle pulse Mortyss sent out. */
    public static final String LAST_CANDLE_TICK = "last_candle_tick";
    /** Game time of the last mark drain. */
    public static final String LAST_DRAIN_TICK = "last_drain_tick";
    /** Game time of the last undead Mortyss called up. */
    public static final String LAST_SUMMON_TICK = "last_summon_tick";
    /** Game time of the last bloom Viren planted. */
    public static final String LAST_BLOOM_TICK = "last_bloom_tick";
    /** Melee hits Khelr has landed since its last finisher. */
    public static final String HIT_COUNTER = "hit_counter";
    /** Game time of Khelr's last war shout. */
    public static final String LAST_SHOUT_TICK = "last_shout_tick";
    /** Chronyx's pending echoes, each due at its own tick. */
    public static final String ECHOES = "echoes";
    /** Chronyx's live slow zones, each expiring at its own tick. */
    public static final String SLOW_ZONES = "slow_zones";
    /** Nyxara's live homing orbs, each expiring at its own tick. */
    public static final String ORBS = "orbs";

    private static final String INTS_KEY = "Ints";
    private static final String MARKS_KEY = "Marks";
    private static final String LONGS_KEY = "Longs";
    private static final String TEMP_BLOCKS_KEY = "TempBlocks";
    private static final String CANDLES_KEY = "Candles";

    private final Map<String, Integer> ints = new HashMap<>();
    private final Map<String, Long> longs = new HashMap<>();
    private final List<BlockPos> tempBlocks = new ArrayList<>();
    private final List<BlockPos> candlePositions = new ArrayList<>();
    private final Map<String, List<TimedMark>> marks = new HashMap<>();

    /**
     * A point the fight is holding on to until a deadline: an echo waiting to
     * land, a zone waiting to lapse, an orb still travelling. Mutable, because
     * the orbs move and count their own blind ticks.
     */
    public static class TimedMark {

        private Vec3 pos;
        private long due;
        private int counter;

        public TimedMark(Vec3 pos, long due) {
            this.pos = pos;
            this.due = due;
        }

        public Vec3 pos() {
            return pos;
        }

        public void setPos(Vec3 pos) {
            this.pos = pos;
        }

        public long due() {
            return due;
        }

        public int counter() {
            return counter;
        }

        public void setCounter(int counter) {
            this.counter = counter;
        }
    }

    public int getInt(String key) {
        return ints.getOrDefault(key, 0);
    }

    public void putInt(String key, int value) {
        ints.put(key, value);
    }

    /** Adds {@code delta} to a counter and returns the new value. */
    public int addInt(String key, int delta) {
        int updated = getInt(key) + delta;
        ints.put(key, updated);
        return updated;
    }

    public long getLong(String key) {
        return longs.getOrDefault(key, 0L);
    }

    public void putLong(String key, long value) {
        longs.put(key, value);
    }

    /** The live marks filed under {@code key}; created empty on first use. */
    public List<TimedMark> marks(String key) {
        return marks.computeIfAbsent(key, k -> new ArrayList<>());
    }

    /** Every block this fight has raised and has still to clean up. */
    public List<BlockPos> tempBlocks() {
        return tempBlocks;
    }

    /** The subset of raised blocks that are Mortyss's candles. */
    public List<BlockPos> candlePositions() {
        return candlePositions;
    }

    /** Drops every counter and every recorded position. */
    public void clear() {
        ints.clear();
        longs.clear();
        tempBlocks.clear();
        candlePositions.clear();
        marks.clear();
    }

    public void save(CompoundTag tag) {
        CompoundTag intTag = new CompoundTag();
        ints.forEach(intTag::putInt);
        CompoundTag longTag = new CompoundTag();
        longs.forEach(longTag::putLong);

        CompoundTag memory = new CompoundTag();
        memory.put(INTS_KEY, intTag);
        memory.put(LONGS_KEY, longTag);
        memory.putLongArray(TEMP_BLOCKS_KEY, packed(tempBlocks));
        memory.putLongArray(CANDLES_KEY, packed(candlePositions));

        ListTag markList = new ListTag();
        marks.forEach((key, list) -> {
            for (TimedMark mark : list) {
                CompoundTag entry = new CompoundTag();
                entry.putString("Key", key);
                entry.putDouble("X", mark.pos().x);
                entry.putDouble("Y", mark.pos().y);
                entry.putDouble("Z", mark.pos().z);
                entry.putLong("Due", mark.due());
                entry.putInt("Counter", mark.counter());
                markList.add(entry);
            }
        });
        memory.put(MARKS_KEY, markList);
        tag.put("EncounterMemory", memory);
    }

    public void load(CompoundTag tag) {
        clear();
        if (!tag.contains("EncounterMemory")) return;
        CompoundTag memory = tag.getCompound("EncounterMemory");

        CompoundTag intTag = memory.getCompound(INTS_KEY);
        for (String key : intTag.getAllKeys()) {
            ints.put(key, intTag.getInt(key));
        }
        CompoundTag longTag = memory.getCompound(LONGS_KEY);
        for (String key : longTag.getAllKeys()) {
            longs.put(key, longTag.getLong(key));
        }
        unpack(memory.getLongArray(TEMP_BLOCKS_KEY), tempBlocks);
        unpack(memory.getLongArray(CANDLES_KEY), candlePositions);

        ListTag markList = memory.getList(MARKS_KEY, Tag.TAG_COMPOUND);
        for (int i = 0; i < markList.size(); i++) {
            CompoundTag entry = markList.getCompound(i);
            TimedMark mark = new TimedMark(
                    new Vec3(entry.getDouble("X"), entry.getDouble("Y"), entry.getDouble("Z")),
                    entry.getLong("Due"));
            mark.setCounter(entry.getInt("Counter"));
            marks(entry.getString("Key")).add(mark);
        }
    }

    private static long[] packed(List<BlockPos> positions) {
        long[] out = new long[positions.size()];
        for (int i = 0; i < positions.size(); i++) {
            out[i] = positions.get(i).asLong();
        }
        return out;
    }

    private static void unpack(long[] values, List<BlockPos> into) {
        for (long value : values) {
            into.add(BlockPos.of(value));
        }
    }
}
