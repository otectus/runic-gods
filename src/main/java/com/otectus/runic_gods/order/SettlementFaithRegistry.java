package com.otectus.runic_gods.order;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Persistent registry of optional settlement-level religious patronage.
 * Keyed by a stable settlement identifier (from MCAKingdoms/Townstead when
 * installed, or a regional chunk-grid bell/shrine key in standalone worlds).
 * Tracks recognized sacred-site IDs so repeated altar visits never duplicate
 * shrine counts or settlement devotion.
 */
public final class SettlementFaithRegistry {

    public record Entry(
            String settlementKey,
            String displayName,
            String dimension,
            BlockPos center,
            String patronGodId,
            String orderId,
            int devotionScore,
            int recognizedShrines,
            long updatedTick,
            Set<String> recognizedSiteIds
    ) {
        public Entry {
            recognizedSiteIds = recognizedSiteIds == null ? Set.of() : Set.copyOf(recognizedSiteIds);
        }

        public Entry(String settlementKey, String displayName, String dimension, BlockPos center,
                     String patronGodId, String orderId, int devotionScore, int recognizedShrines, long updatedTick) {
            this(settlementKey, displayName, dimension, center, patronGodId, orderId,
                    devotionScore, recognizedShrines, updatedTick, Set.of());
        }

        public CompoundTag save() {
            CompoundTag tag = new CompoundTag();
            tag.putString("Key", settlementKey);
            tag.putString("Name", displayName);
            tag.putString("Dim", dimension);
            tag.putInt("X", center.getX());
            tag.putInt("Y", center.getY());
            tag.putInt("Z", center.getZ());
            tag.putString("GodId", patronGodId);
            tag.putString("OrderId", orderId);
            tag.putInt("Devotion", devotionScore);
            tag.putInt("Shrines", recognizedShrines);
            tag.putLong("Updated", updatedTick);
            ListTag sites = new ListTag();
            for (String siteId : recognizedSiteIds) {
                sites.add(StringTag.valueOf(siteId));
            }
            tag.put("SiteIds", sites);
            return tag;
        }

        @Nullable
        public static Entry load(CompoundTag tag) {
            if (!tag.contains("Key", Tag.TAG_STRING) || !tag.contains("GodId", Tag.TAG_STRING)) {
                return null;
            }
            Set<String> siteIds = new LinkedHashSet<>();
            if (tag.contains("SiteIds", Tag.TAG_LIST)) {
                ListTag list = tag.getList("SiteIds", Tag.TAG_STRING);
                for (int i = 0; i < list.size(); i++) {
                    String id = list.getString(i);
                    if (!id.isEmpty()) siteIds.add(id);
                }
            }
            return new Entry(
                    tag.getString("Key"),
                    tag.getString("Name"),
                    tag.getString("Dim"),
                    new BlockPos(tag.getInt("X"), tag.getInt("Y"), tag.getInt("Z")),
                    tag.getString("GodId"),
                    tag.getString("OrderId"),
                    Math.max(0, tag.getInt("Devotion")),
                    Math.max(siteIds.size(), Math.max(0, tag.getInt("Shrines"))),
                    Math.max(0L, tag.getLong("Updated")),
                    siteIds);
        }
    }

    private final Map<String, Entry> entries = new LinkedHashMap<>();

    public Collection<Entry> all() {
        return Collections.unmodifiableCollection(entries.values());
    }

    public Optional<Entry> get(String key) {
        return Optional.ofNullable(entries.get(key));
    }

    public Optional<Entry> findNear(String dimension, BlockPos pos, int radius) {
        double maxSq = (double) radius * radius;
        Entry best = null;
        double bestDist = Double.MAX_VALUE;
        for (Entry entry : entries.values()) {
            if (!entry.dimension().equals(dimension)) continue;
            double dist = entry.center().distSqr(pos);
            if (dist <= maxSq && dist < bestDist) {
                bestDist = dist;
                best = entry;
            }
        }
        return Optional.ofNullable(best);
    }

    public void put(Entry entry) {
        entries.put(entry.settlementKey(), entry);
    }

    public boolean remove(String key) {
        return entries.remove(key) != null;
    }

    public void clear() {
        entries.clear();
    }

    public ListTag save() {
        ListTag list = new ListTag();
        for (Entry entry : entries.values()) {
            list.add(entry.save());
        }
        return list;
    }

    public void load(ListTag list) {
        entries.clear();
        if (list == null) return;
        for (int i = 0; i < list.size(); i++) {
            Entry entry = Entry.load(list.getCompound(i));
            if (entry != null) {
                entries.put(entry.settlementKey(), entry);
            }
        }
    }
}
