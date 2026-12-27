package com.otectus.runic_gods.offering;

import net.minecraft.core.registries.BuiltInRegistries;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.Item;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * The 0.2 offering history: the last fifty offering clicks. Kept only so a 0.2
 * save can be read and migrated into {@link OfferingLedger}; nothing records into
 * it any more.
 */
public class OfferingHistory {
    private static final int MAX_ENTRIES = 50;
    private static final long DEFAULT_WINDOW_MS = 24 * 3_600_000L; // 24 hours

    private final Deque<OfferingEntry> entries = new ArrayDeque<>();

    public record OfferingEntry(String itemId, long epochMs) {
        public CompoundTag save() {
            CompoundTag tag = new CompoundTag();
            tag.putString("ItemId", itemId);
            tag.putLong("EpochMs", epochMs);
            return tag;
        }

        public static OfferingEntry load(CompoundTag tag) {
            return new OfferingEntry(
                    tag.getString("ItemId"),
                    tag.getLong("EpochMs")
            );
        }
    }

    public void record(Item item) {
        record(BuiltInRegistries.ITEM.getKey(item).toString());
    }

    /**
     * Records an offering by item ID string. Package-private for testability.
     */
    void record(String itemId) {
        pruneOld(DEFAULT_WINDOW_MS);
        entries.addLast(new OfferingEntry(itemId, System.currentTimeMillis()));

        while (entries.size() > MAX_ENTRIES) {
            entries.removeFirst();
        }
    }

    public int countRecent(Item item, long withinMs) {
        String itemId = BuiltInRegistries.ITEM.getKey(item).toString();
        long cutoff = System.currentTimeMillis() - withinMs;
        return (int) entries.stream()
                .filter(e -> e.itemId().equals(itemId) && e.epochMs() > cutoff)
                .count();
    }

    public int countRecent(Item item) {
        return countRecent(item, DEFAULT_WINDOW_MS);
    }

    public float computeDiminishingMultiplier(Item item) {
        int recentCount = countRecent(item);
        if (recentCount == 0) {
            return 1.0f;
        }
        // Each repeat reduces value by 25%
        return (float) Math.pow(0.75, recentCount);
    }

    public void pruneOld(long olderThanMs) {
        long cutoff = System.currentTimeMillis() - olderThanMs;
        entries.removeIf(e -> e.epochMs() < cutoff);
    }

    public void clear() {
        entries.clear();
    }

    public int size() {
        return entries.size();
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        ListTag list = new ListTag();
        for (OfferingEntry entry : entries) {
            list.add(entry.save());
        }
        tag.put("Entries", list);
        return tag;
    }

    public void load(CompoundTag tag) {
        entries.clear();
        if (tag.contains("Entries", Tag.TAG_LIST)) {
            ListTag list = tag.getList("Entries", Tag.TAG_COMPOUND);
            for (int i = 0; i < list.size(); i++) {
                entries.addLast(OfferingEntry.load(list.getCompound(i)));
            }
        }
        pruneOld(DEFAULT_WINDOW_MS);
    }

    /** Entries per item id inside the 24-hour window; used only to migrate a 0.2 save. */
    public java.util.Map<String, Integer> countsByItem() {
        pruneOld(DEFAULT_WINDOW_MS);
        java.util.Map<String, Integer> counts = new java.util.LinkedHashMap<>();
        for (OfferingEntry entry : entries) {
            counts.merge(entry.itemId(), 1, Integer::sum);
        }
        return counts;
    }

    public static OfferingHistory fromTag(CompoundTag tag) {
        OfferingHistory history = new OfferingHistory();
        history.load(tag);
        return history;
    }
}
