package com.otectus.runic_gods.status;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * One player's divine status, composed on the server from the compiled
 * definitions and sent only to that player. Every line is a finished
 * component, so the client draws what the server decided and never consults
 * a registry it does not have.
 *
 * {@code session} names the server run that wrote it and {@code revision}
 * orders it within that run, so a stale packet can never overwrite a newer
 * view or reopen a screen after a reconnect.
 */
public record StatusSnapshot(UUID session, long revision, Map<Tab, List<Component>> tabs) {

    /** Summary first; everything else on demand. */
    public enum Tab {
        SUMMARY, BLESSINGS, WORSHIP, DEVOTION, RITUALS, AFFLICTIONS, ENCOUNTERS, RIVALRY;

        public String key() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    public static final int MAX_LINES = 64;

    public StatusSnapshot {
        Map<Tab, List<Component>> copy = new EnumMap<>(Tab.class);
        for (Tab tab : Tab.values()) {
            List<Component> lines = tabs.getOrDefault(tab, List.of());
            copy.put(tab, List.copyOf(lines.subList(0, Math.min(MAX_LINES, lines.size()))));
        }
        tabs = java.util.Collections.unmodifiableMap(copy);
    }

    public List<Component> lines(Tab tab) {
        return tabs.getOrDefault(tab, List.of());
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeUUID(session);
        buf.writeLong(revision);
        for (Tab tab : Tab.values()) {
            List<Component> lines = lines(tab);
            buf.writeVarInt(lines.size());
            for (Component line : lines) {
                buf.writeUtf(Component.Serializer.toJson(line, net.minecraft.core.RegistryAccess.EMPTY), 262144);
            }
        }
    }

    public static StatusSnapshot decode(FriendlyByteBuf buf) {
        UUID session = buf.readUUID();
        long revision = buf.readLong();
        Map<Tab, List<Component>> tabs = new EnumMap<>(Tab.class);
        for (Tab tab : Tab.values()) {
            int count = buf.readVarInt();
            if (count < 0 || count > MAX_LINES) {
                throw new IllegalArgumentException("status tab " + tab + " has " + count + " lines");
            }
            List<Component> lines = new ArrayList<>(count);
            for (int i = 0; i < count; i++) {
                Component parsed = Component.Serializer.fromJson(buf.readUtf(262144), net.minecraft.core.RegistryAccess.EMPTY);
                lines.add(parsed != null ? parsed : Component.empty());
            }
            tabs.put(tab, lines);
        }
        return new StatusSnapshot(session, revision, tabs);
    }
}
