package com.otectus.runic_gods.worldstate;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Unique boss rewards as durable claims rather than dropped items.
 *
 * Every entitlement gets a deterministic id - encounter, player, slot - so a
 * second death callback, a retried delivery or a reload finds the existing
 * claim instead of minting another weapon. A claim is written PENDING before
 * anything is handed over and marked DELIVERED in the same server tick the item
 * enters the player's inventory; a full inventory or an absent player leaves it
 * pending, to be claimed at a monument, with {@code /runic_gods rewards claim},
 * or on the next login.
 *
 * Crash boundary: the ledger and player inventories are written by the same
 * world save. A crash after delivery but before the next save rolls both back
 * together (the claim is pending again and the item is not in the inventory);
 * nothing in between is visible to a later session. Delivered receipts are kept
 * for seven days of server time so duplicate callbacks stay idempotent.
 */
public final class RewardLedger {

    public enum Kind {
        SIGIL, WEAPON, TOKEN_REFUND, QUEST_REWARD;

        public String key() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    public enum State { PENDING, DELIVERED }

    public record Entry(String id, UUID player, String godId, Kind kind, CompoundTag item, State state,
                        long createdTick, long deliveredTick) {
        public ItemStack stack() {
            return ItemStack.parseOptional(registries(), item);
        }

        Entry delivered(long now) {
            return new Entry(id, player, godId, kind, item, State.DELIVERED, createdTick, now);
        }

        CompoundTag save() {
            CompoundTag tag = new CompoundTag();
            tag.putString("Id", id);
            tag.putUUID("Player", player);
            tag.putString("God", godId);
            tag.putString("Kind", kind.name());
            tag.put("Item", item.copy());
            tag.putString("State", state.name());
            tag.putLong("Created", createdTick);
            tag.putLong("Delivered", deliveredTick);
            return tag;
        }

        @Nullable
        static Entry load(CompoundTag tag) {
            try {
                if (!tag.hasUUID("Player")) return null;
                return new Entry(tag.getString("Id"), tag.getUUID("Player"), tag.getString("God"),
                        Kind.valueOf(tag.getString("Kind")), tag.getCompound("Item").copy(),
                        State.valueOf(tag.getString("State")), tag.getLong("Created"), tag.getLong("Delivered"));
            } catch (IllegalArgumentException e) {
                return null;
            }
        }
    }

    /** Delivered receipts older than this are forgotten: seven days of server ticks. */
    public static final long RECEIPT_TICKS = 7L * 24_000L * 72L;
    public static final int MAX_ENTRIES = 4096;

    private static net.minecraft.core.HolderLookup.Provider registries() {
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        return server != null ? server.registryAccess() : net.minecraft.core.RegistryAccess.EMPTY;
    }

    private final LinkedHashMap<String, Entry> entries = new LinkedHashMap<>();

    public static String rewardId(UUID encounter, UUID player, String slot) {
        return encounter + "/" + player + "/" + slot;
    }

    public boolean has(String id) {
        return entries.containsKey(id);
    }

    @Nullable
    public Entry get(String id) {
        return entries.get(id);
    }

    /** Records an entitlement once; a repeated grant returns the existing claim unchanged. */
    public Entry grant(String id, UUID player, String godId, Kind kind, ItemStack stack, long now) {
        Entry existing = entries.get(id);
        if (existing != null) {
            return existing;
        }
        net.minecraft.nbt.Tag saved = stack.saveOptional(registries());
        CompoundTag itemTag = saved instanceof CompoundTag ct ? ct : new CompoundTag();
        Entry entry = new Entry(id, player, godId, kind, itemTag, State.PENDING, now, 0L);
        entries.put(id, entry);
        prune(now);
        return entry;
    }

    public void markDelivered(String id, long now) {
        Entry entry = entries.get(id);
        if (entry != null && entry.state() == State.PENDING) {
            entries.put(id, entry.delivered(now));
        }
    }

    public List<Entry> pendingFor(UUID player) {
        List<Entry> pending = new ArrayList<>();
        for (Entry entry : entries.values()) {
            if (entry.state() == State.PENDING && entry.player().equals(player)) {
                pending.add(entry);
            }
        }
        return pending;
    }

    public List<Entry> all() {
        return List.copyOf(entries.values());
    }

    public void prune(long now) {
        entries.values().removeIf(entry -> entry.state() == State.DELIVERED && now - entry.deliveredTick() > RECEIPT_TICKS);
        Iterator<Map.Entry<String, Entry>> oldest = entries.entrySet().iterator();
        while (entries.size() > MAX_ENTRIES && oldest.hasNext()) {
            // Never drop an undelivered claim to make room.
            if (oldest.next().getValue().state() == State.DELIVERED) {
                oldest.remove();
            }
        }
    }

    public ListTag save() {
        ListTag list = new ListTag();
        entries.values().forEach(entry -> list.add(entry.save()));
        return list;
    }

    public void load(ListTag list) {
        entries.clear();
        for (int i = 0; i < list.size(); i++) {
            Entry entry = Entry.load(list.getCompound(i));
            if (entry != null && !entry.id().isEmpty()) {
                entries.put(entry.id(), entry);
            }
        }
    }

    static boolean isList(CompoundTag root, String key) {
        return root.contains(key, Tag.TAG_LIST);
    }
}
