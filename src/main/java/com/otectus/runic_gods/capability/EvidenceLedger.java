package com.otectus.runic_gods.capability;

import net.minecraft.nbt.CompoundTag;

import java.util.EnumMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Server-observed evidence an offering rule may ask for, held on the player
 * rather than stamped into item NBT (which would make every crafted item
 * unstackable with an unmarked copy).
 *
 * Each kind keeps a bounded count of credits per item id: crafting or smelting
 * an item adds {@link Kind#CRAFTED} credit, an item dropped by a hostile mob the
 * player killed adds {@link Kind#KILL} credit, and one dropped by undead adds
 * {@link Kind#DEATHBOUND} credit too. An accepted offering spends one credit per
 * unit; a refused one spends nothing. Oldest item ids are evicted first.
 */
public final class EvidenceLedger {

    public enum Kind {
        CRAFTED,
        KILL,
        DEATHBOUND;

        public String key() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    /** Item ids remembered per kind. */
    public static final int MAX_ITEMS = 64;
    /** Credits one item id may bank. */
    public static final int MAX_CREDITS = 256;

    private final Map<Kind, LinkedHashMap<String, Integer>> credits = new EnumMap<>(Kind.class);

    public int credits(Kind kind, String itemId) {
        Map<String, Integer> perItem = credits.get(kind);
        return perItem == null ? 0 : perItem.getOrDefault(itemId, 0);
    }

    public void add(Kind kind, String itemId, int amount) {
        if (itemId == null || amount <= 0) {
            return;
        }
        LinkedHashMap<String, Integer> perItem = credits.computeIfAbsent(kind, k -> new LinkedHashMap<>());
        int current = perItem.getOrDefault(itemId, 0);
        // Re-insert so the most recently earned item is the last to be evicted.
        perItem.remove(itemId);
        perItem.put(itemId, Math.min(MAX_CREDITS, current + amount));
        Iterator<String> oldest = perItem.keySet().iterator();
        while (perItem.size() > MAX_ITEMS && oldest.hasNext()) {
            oldest.next();
            oldest.remove();
        }
    }

    /** @return how many credits were actually spent (never more than were banked) */
    public int spend(Kind kind, String itemId, int amount) {
        Map<String, Integer> perItem = credits.get(kind);
        if (perItem == null || amount <= 0) {
            return 0;
        }
        int current = perItem.getOrDefault(itemId, 0);
        int spent = Math.min(current, amount);
        if (current - spent <= 0) {
            perItem.remove(itemId);
        } else {
            perItem.put(itemId, current - spent);
        }
        return spent;
    }

    public void clear() {
        credits.clear();
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        for (var kind : credits.entrySet()) {
            CompoundTag perItem = new CompoundTag();
            kind.getValue().forEach(perItem::putInt);
            tag.put(kind.getKey().key(), perItem);
        }
        return tag;
    }

    public void load(CompoundTag tag) {
        credits.clear();
        for (Kind kind : Kind.values()) {
            if (!tag.contains(kind.key())) continue;
            CompoundTag perItem = tag.getCompound(kind.key());
            for (String itemId : perItem.getAllKeys()) {
                add(kind, itemId, Math.max(0, Math.min(MAX_CREDITS, perItem.getInt(itemId))));
            }
        }
    }

    public void copyFrom(EvidenceLedger other) {
        load(other.save());
    }
}
