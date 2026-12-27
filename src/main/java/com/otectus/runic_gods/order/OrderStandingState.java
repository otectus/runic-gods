package com.otectus.runic_gods.order;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Per-player standing across Religious Orders. Standing is earned through
 * pilgrimages, devotional quests, sanctuary service, and offerings, and
 * reflects rivalry diplomacy across orders without forcing religious binding.
 */
public final class OrderStandingState {

    public enum Rank {
        OUTSIDER(0),
        SUPPLICANT(10),
        ACOLYTE(35),
        WARDEN(75),
        REPRESENTATIVE(140);

        private final int threshold;

        Rank(int threshold) {
            this.threshold = threshold;
        }

        public int threshold() {
            return threshold;
        }

        public String key() {
            return name().toLowerCase(Locale.ROOT);
        }

        public static Rank forStanding(int points) {
            Rank best = OUTSIDER;
            for (Rank rank : values()) {
                if (points >= rank.threshold) {
                    best = rank;
                }
            }
            return best;
        }
    }

    @Nullable
    private String activeOrderId;
    private final Map<String, Integer> standing = new LinkedHashMap<>();
    private final Set<String> insigniaClaimed = new LinkedHashSet<>();

    @Nullable
    public String activeOrderId() {
        return activeOrderId;
    }

    public void setActiveOrderId(@Nullable String orderId) {
        this.activeOrderId = orderId == null || orderId.isEmpty() ? null : orderId;
    }

    public int standing(String orderId) {
        return standing.getOrDefault(orderId, 0);
    }

    public Rank rank(String orderId) {
        return Rank.forStanding(standing(orderId));
    }

    public int addStanding(String orderId, int delta) {
        int next = Math.max(-100, Math.min(500, standing(orderId) + delta));
        if (next == 0) {
            standing.remove(orderId);
        } else {
            standing.put(orderId, next);
        }
        return next;
    }

    public Map<String, Integer> allStanding() {
        return Collections.unmodifiableMap(standing);
    }

    public boolean hasClaimedInsignia(String orderId) {
        return insigniaClaimed.contains(orderId);
    }

    public void markInsigniaClaimed(String orderId) {
        insigniaClaimed.add(orderId);
    }

    public void clearAll() {
        activeOrderId = null;
        standing.clear();
        insigniaClaimed.clear();
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        if (activeOrderId != null && !activeOrderId.isEmpty()) {
            tag.putString("ActiveOrder", activeOrderId);
        }
        if (!standing.isEmpty()) {
            CompoundTag map = new CompoundTag();
            standing.forEach(map::putInt);
            tag.put("Standing", map);
        }
        if (!insigniaClaimed.isEmpty()) {
            ListTag list = new ListTag();
            for (String id : insigniaClaimed) {
                list.add(StringTag.valueOf(id));
            }
            tag.put("Insignia", list);
        }
        return tag;
    }

    public void load(CompoundTag tag) {
        clearAll();
        if (tag == null || tag.isEmpty()) {
            return;
        }
        if (tag.contains("ActiveOrder", Tag.TAG_STRING)) {
            String raw = tag.getString("ActiveOrder");
            activeOrderId = raw.isEmpty() ? null : raw;
        }
        if (tag.contains("Standing", Tag.TAG_COMPOUND)) {
            CompoundTag map = tag.getCompound("Standing");
            for (String key : map.getAllKeys()) {
                standing.put(key, Math.max(-100, Math.min(500, map.getInt(key))));
            }
        }
        if (tag.contains("Insignia", Tag.TAG_LIST)) {
            ListTag list = tag.getList("Insignia", Tag.TAG_STRING);
            for (int i = 0; i < list.size(); i++) {
                String id = list.getString(i);
                if (!id.isEmpty()) {
                    insigniaClaimed.add(id);
                }
            }
        }
    }

    public void copyFrom(OrderStandingState other) {
        load(other.save());
    }
}
