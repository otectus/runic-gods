package com.otectus.runic_gods.site;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * Per-player record of discovered Sacred Sites, completed pilgrimages, and
 * read Inscribed Steles so discovery rewards and pilgrimage cooldowns are
 * idempotent and survive relogs and server restarts.
 */
public final class PilgrimageState {

    private final Set<String> discoveredSiteIds = new LinkedHashSet<>();
    private final Map<String, Long> lastPilgrimageTicks = new LinkedHashMap<>();
    private final Set<String> readSteles = new LinkedHashSet<>();

    public boolean hasDiscovered(String siteId) {
        return discoveredSiteIds.contains(siteId);
    }

    /** Records first-time discovery; returns true only on the initial visit. */
    public boolean markDiscovered(String siteId) {
        return discoveredSiteIds.add(siteId);
    }

    public Set<String> discoveredSites() {
        return Collections.unmodifiableSet(discoveredSiteIds);
    }

    public int discoveredCount() {
        return discoveredSiteIds.size();
    }

    public long lastPilgrimageTick(String siteId) {
        return lastPilgrimageTicks.getOrDefault(siteId, -1L);
    }

    public boolean canPilgrimage(String siteId, long nowTick, long cooldownTicks) {
        long last = lastPilgrimageTick(siteId);
        return last < 0L || nowTick - last >= cooldownTicks;
    }

    public void markPilgrimage(String siteId, long nowTick) {
        discoveredSiteIds.add(siteId);
        lastPilgrimageTicks.put(siteId, nowTick);
    }

    public boolean markSteleRead(String steleKey) {
        return readSteles.add(steleKey);
    }

    public Set<String> readSteles() {
        return Collections.unmodifiableSet(readSteles);
    }

    public void clearAll() {
        discoveredSiteIds.clear();
        lastPilgrimageTicks.clear();
        readSteles.clear();
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        if (!discoveredSiteIds.isEmpty()) {
            ListTag list = new ListTag();
            for (String id : discoveredSiteIds) {
                list.add(StringTag.valueOf(id));
            }
            tag.put("Discovered", list);
        }
        if (!lastPilgrimageTicks.isEmpty()) {
            CompoundTag map = new CompoundTag();
            lastPilgrimageTicks.forEach(map::putLong);
            tag.put("Pilgrimages", map);
        }
        if (!readSteles.isEmpty()) {
            ListTag list = new ListTag();
            for (String key : readSteles) {
                list.add(StringTag.valueOf(key));
            }
            tag.put("Steles", list);
        }
        return tag;
    }

    public void load(CompoundTag tag) {
        clearAll();
        if (tag == null || tag.isEmpty()) {
            return;
        }
        if (tag.contains("Discovered", Tag.TAG_LIST)) {
            ListTag list = tag.getList("Discovered", Tag.TAG_STRING);
            for (int i = 0; i < list.size(); i++) {
                String id = list.getString(i);
                if (!id.isEmpty()) {
                    discoveredSiteIds.add(id);
                }
            }
        }
        if (tag.contains("Pilgrimages", Tag.TAG_COMPOUND)) {
            CompoundTag map = tag.getCompound("Pilgrimages");
            for (String key : map.getAllKeys()) {
                lastPilgrimageTicks.put(key, map.getLong(key));
            }
        }
        if (tag.contains("Steles", Tag.TAG_LIST)) {
            ListTag list = tag.getList("Steles", Tag.TAG_STRING);
            for (int i = 0; i < list.size(); i++) {
                String key = list.getString(i);
                if (!key.isEmpty()) {
                    readSteles.add(key);
                }
            }
        }
    }

    public void copyFrom(PilgrimageState other) {
        load(other.save());
    }
}
