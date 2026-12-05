package com.otectus.runic_gods.monument.ritual;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A player's ritual choices and the ritual effects still running for them:
 * which unlocked ritual is selected per god, ritual options, how many seeded
 * draws each chance ritual has made (so a preview cannot be rerolled), and the
 * single active anchor, pact and task. Times are server game ticks.
 */
public final class RitualState {

    private static final int MAX_ENTRIES = 32;

    /** A place the player may return to once with their relic. */
    public record Anchor(Kind kind, String dimension, double x, double y, double z, long expiresTick, boolean armed) {
        public enum Kind { TIMELINE, LEDGER }

        CompoundTag save() {
            CompoundTag tag = new CompoundTag();
            tag.putString("Kind", kind.name());
            tag.putString("Dim", dimension);
            tag.putDouble("X", x);
            tag.putDouble("Y", y);
            tag.putDouble("Z", z);
            tag.putLong("Expires", expiresTick);
            tag.putBoolean("Armed", armed);
            return tag;
        }

        @Nullable
        static Anchor load(CompoundTag tag) {
            try {
                return new Anchor(Kind.valueOf(tag.getString("Kind")), tag.getString("Dim"), tag.getDouble("X"),
                        tag.getDouble("Y"), tag.getDouble("Z"), tag.getLong("Expires"), tag.getBoolean("Armed"));
            } catch (IllegalArgumentException e) {
                return null;
            }
        }
    }

    /** The effects a Wild Pact applied, as {@code effect@amplifier}, so ending it removes exactly those. */
    public record Pact(List<String> effects, long endsTick) {
        CompoundTag save() {
            CompoundTag tag = new CompoundTag();
            ListTag list = new ListTag();
            effects.forEach(effect -> list.add(StringTag.valueOf(effect)));
            tag.put("Effects", list);
            tag.putLong("Ends", endsTick);
            return tag;
        }

        static Pact load(CompoundTag tag) {
            List<String> effects = new ArrayList<>();
            ListTag list = tag.getList("Effects", Tag.TAG_STRING);
            for (int i = 0; i < list.size() && i < 8; i++) {
                effects.add(list.getString(i));
            }
            return new Pact(List.copyOf(effects), tag.getLong("Ends"));
        }
    }

    /** A ritual's tracked task, such as Green Oath's replanting. */
    public record Task(String kind, int goal, int progress, long deadlineTick, float reward) {
        Task advanced(int amount) {
            return new Task(kind, goal, Math.min(goal, progress + amount), deadlineTick, reward);
        }

        CompoundTag save() {
            CompoundTag tag = new CompoundTag();
            tag.putString("Kind", kind);
            tag.putInt("Goal", goal);
            tag.putInt("Progress", progress);
            tag.putLong("Deadline", deadlineTick);
            tag.putFloat("Reward", reward);
            return tag;
        }

        static Task load(CompoundTag tag) {
            return new Task(tag.getString("Kind"), Math.max(1, tag.getInt("Goal")), Math.max(0, tag.getInt("Progress")),
                    tag.getLong("Deadline"), Math.max(0f, tag.getFloat("Reward")));
        }
    }

    private final Map<String, String> selected = new LinkedHashMap<>();
    private final Map<String, String> lastUsed = new LinkedHashMap<>();
    private final Map<String, String> options = new LinkedHashMap<>();
    private final Map<String, Integer> draws = new LinkedHashMap<>();
    @Nullable
    private Anchor anchor;
    @Nullable
    private Pact pact;
    @Nullable
    private Task task;

    @Nullable
    public String selected(String god) {
        return selected.get(god);
    }

    public void select(String god, String type) {
        put(selected, god, type);
    }

    @Nullable
    public String lastUsed(String god) {
        return lastUsed.get(god);
    }

    public void used(String god, String type) {
        put(lastUsed, god, type);
    }

    @Nullable
    public String option(String type) {
        return options.get(type);
    }

    public void setOption(String type, String value) {
        put(options, type, value);
    }

    /** Seeded draws a chance ritual has made for this god; the next draw's seed depends on it. */
    public int draws(String god, String type) {
        return draws.getOrDefault(god + "|" + type, 0);
    }

    public void drew(String god, String type) {
        String key = god + "|" + type;
        if (draws.size() < MAX_ENTRIES || draws.containsKey(key)) {
            draws.merge(key, 1, Integer::sum);
        }
    }

    @Nullable
    public Anchor anchor() {
        return anchor;
    }

    public void setAnchor(@Nullable Anchor anchor) {
        this.anchor = anchor;
    }

    @Nullable
    public Pact pact() {
        return pact;
    }

    public void setPact(@Nullable Pact pact) {
        this.pact = pact;
    }

    @Nullable
    public Task task() {
        return task;
    }

    public void setTask(@Nullable Task task) {
        this.task = task;
    }

    private static void put(Map<String, String> map, String key, String value) {
        if (map.size() < MAX_ENTRIES || map.containsKey(key)) {
            map.put(key, value);
        }
    }

    /** The binding ended: running rituals end with it; choices and draw counts stay. */
    public void endBinding() {
        anchor = null;
        pact = null;
        task = null;
    }

    public void clearAll() {
        selected.clear();
        lastUsed.clear();
        options.clear();
        draws.clear();
        endBinding();
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.put("Selected", strings(selected));
        tag.put("LastUsed", strings(lastUsed));
        tag.put("Options", strings(options));
        CompoundTag drawTag = new CompoundTag();
        draws.forEach(drawTag::putInt);
        tag.put("Draws", drawTag);
        if (anchor != null) tag.put("Anchor", anchor.save());
        if (pact != null) tag.put("Pact", pact.save());
        if (task != null) tag.put("Task", task.save());
        return tag;
    }

    public void load(CompoundTag tag) {
        clearAll();
        readStrings(tag.getCompound("Selected"), selected);
        readStrings(tag.getCompound("LastUsed"), lastUsed);
        readStrings(tag.getCompound("Options"), options);
        CompoundTag drawTag = tag.getCompound("Draws");
        for (String key : drawTag.getAllKeys()) {
            if (draws.size() < MAX_ENTRIES) draws.put(key, Math.max(0, drawTag.getInt(key)));
        }
        anchor = tag.contains("Anchor") ? Anchor.load(tag.getCompound("Anchor")) : null;
        pact = tag.contains("Pact") ? Pact.load(tag.getCompound("Pact")) : null;
        task = tag.contains("Task") ? Task.load(tag.getCompound("Task")) : null;
    }

    public void copyFrom(RitualState other) {
        load(other.save());
    }

    private static CompoundTag strings(Map<String, String> map) {
        CompoundTag tag = new CompoundTag();
        map.forEach(tag::putString);
        return tag;
    }

    private static void readStrings(CompoundTag tag, Map<String, String> into) {
        for (String key : tag.getAllKeys()) {
            if (into.size() < MAX_ENTRIES) into.put(key, tag.getString(key));
        }
    }
}
