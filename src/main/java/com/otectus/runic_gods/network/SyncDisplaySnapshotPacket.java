package com.otectus.runic_gods.network;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.util.ClientDist;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import com.otectus.runic_gods.data.DisplaySnapshot;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The display snapshot - the sanitized view of the pantheon HUDs, tooltips,
 * hints and the codex read - and the id of the server run that wrote it. Sent
 * on login and after every reload; evidence rules and other server-only
 * content are never part of it.
 */
public class SyncDisplaySnapshotPacket implements CustomPacketPayload {
    public static final Type<SyncDisplaySnapshotPacket> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, "sync_display_snapshot"));
    public static final StreamCodec<RegistryFriendlyByteBuf, SyncDisplaySnapshotPacket> STREAM_CODEC =
            StreamCodec.of((buf, msg) -> encode(msg, buf), SyncDisplaySnapshotPacket::decode);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }


    private static final int LIST = 64;
    private static final int TEXT = 512;

    private final UUID session;
    private final DisplaySnapshot snapshot;

    public SyncDisplaySnapshotPacket(UUID session, DisplaySnapshot snapshot) {
        this.session = session;
        this.snapshot = snapshot;
    }

    public static void encode(SyncDisplaySnapshotPacket msg, FriendlyByteBuf buf) {
        buf.writeUUID(msg.session);
        buf.writeLong(msg.snapshot.revision());
        List<DisplaySnapshot.GodDisplay> gods = new ArrayList<>(msg.snapshot.gods().values());
        buf.writeVarInt(Math.min(PacketLimits.GODS, gods.size()));
        for (int i = 0; i < gods.size() && i < PacketLimits.GODS; i++) {
            DisplaySnapshot.GodDisplay god = gods.get(i);
            buf.writeResourceLocation(god.id());
            buf.writeUtf(god.displayName(), PacketLimits.NAME);
            buf.writeUtf(god.divineDomain(), PacketLimits.DOMAIN);
            writeList(buf, god.domains(), PacketLimits.DOMAIN);
            buf.writeUtf(clip(god.philosophy()), TEXT);
            buf.writeUtf(god.primaryRival(), PacketLimits.ID);
            buf.writeUtf(god.secondaryRival(), PacketLimits.ID);
            buf.writeVarIntArray(god.thresholds());
            buf.writeFloat(god.favorCap());
            DisplaySnapshot.OfferingSummary offerings = god.offerings();
            writeList(buf, offerings.acceptItems(), PacketLimits.ID);
            writeList(buf, offerings.acceptTags(), PacketLimits.ID);
            writeList(buf, offerings.denyTags(), PacketLimits.ID);
            buf.writeUtf(offerings.minRarity(), PacketLimits.DOMAIN);
            buf.writeBoolean(offerings.mustBeUnused());
            writeList(buf, offerings.evidence(), PacketLimits.DOMAIN);
        }
    }

    public static SyncDisplaySnapshotPacket decode(FriendlyByteBuf buf) {
        UUID session = buf.readUUID();
        long revision = buf.readLong();
        int count = PacketLimits.count(buf.readVarInt(), PacketLimits.GODS, "display god");
        Map<ResourceLocation, DisplaySnapshot.GodDisplay> gods = new HashMap<>();
        for (int i = 0; i < count; i++) {
            ResourceLocation id = buf.readResourceLocation();
            String name = buf.readUtf(PacketLimits.NAME);
            String domain = buf.readUtf(PacketLimits.DOMAIN);
            List<String> domains = readList(buf, PacketLimits.DOMAIN);
            String philosophy = buf.readUtf(TEXT);
            String primary = buf.readUtf(PacketLimits.ID);
            String secondary = buf.readUtf(PacketLimits.ID);
            int[] thresholds = buf.readVarIntArray(8);
            float cap = PacketLimits.finite(buf.readFloat(), 0, 100000, "favor cap");
            DisplaySnapshot.OfferingSummary offerings = new DisplaySnapshot.OfferingSummary(
                    readList(buf, PacketLimits.ID), readList(buf, PacketLimits.ID), readList(buf, PacketLimits.ID),
                    buf.readUtf(PacketLimits.DOMAIN), buf.readBoolean(), readList(buf, PacketLimits.DOMAIN));
            gods.put(id, new DisplaySnapshot.GodDisplay(id, name, domain, domains, philosophy, primary, secondary,
                    thresholds.length == 4 ? thresholds : new int[]{10, 35, 70, 95}, cap, offerings));
        }
        return new SyncDisplaySnapshotPacket(session, new DisplaySnapshot(revision, gods));
    }

    private static String clip(String text) {
        return text.length() > TEXT ? text.substring(0, TEXT) : text;
    }

    private static void writeList(FriendlyByteBuf buf, List<String> values, int maxLength) {
        int size = Math.min(LIST, values.size());
        buf.writeVarInt(size);
        for (int i = 0; i < size; i++) {
            String value = values.get(i);
            buf.writeUtf(value.length() > maxLength ? value.substring(0, maxLength) : value, maxLength);
        }
    }

    private static List<String> readList(FriendlyByteBuf buf, int maxLength) {
        int size = PacketLimits.count(buf.readVarInt(), LIST, "display list");
        List<String> values = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            values.add(buf.readUtf(maxLength));
        }
        return values;
    }

    public static void handle(SyncDisplaySnapshotPacket msg, IPayloadContext ctx) {
        ctx.enqueueWork(() -> ClientDist.run(() -> () ->
                com.otectus.runic_gods.client.ClientPacketHooks.handleDisplaySnapshot(msg.session, msg.snapshot)));
    }
}
