package com.otectus.runic_gods.network;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.util.ClientDist;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import net.minecraft.network.FriendlyByteBuf;


/**
 * Sent once when a prayer session begins. The client interpolates the progress
 * bar from the shared game time, so the periodic {@link PrayerProgressPacket}
 * is only needed as a reconcile.
 */
public class PrayerStartPacket implements CustomPacketPayload {
    public static final Type<PrayerStartPacket> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, "prayer_start"));
    public static final StreamCodec<RegistryFriendlyByteBuf, PrayerStartPacket> STREAM_CODEC =
            StreamCodec.of((buf, msg) -> encode(msg, buf), PrayerStartPacket::decode);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    private final long startServerTick;
    private final int durationTicks;

    public PrayerStartPacket(long startServerTick, int durationTicks) {
        this.startServerTick = startServerTick;
        this.durationTicks = durationTicks;
    }

    public static void encode(PrayerStartPacket packet, FriendlyByteBuf buf) {
        buf.writeLong(packet.startServerTick);
        buf.writeVarInt(packet.durationTicks);
    }

    public static PrayerStartPacket decode(FriendlyByteBuf buf) {
        long startServerTick = buf.readLong();
        int durationTicks = PacketLimits.count(buf.readVarInt(), 72000000, "prayer ticks");
        return new PrayerStartPacket(startServerTick, durationTicks);
    }

    public static void handle(PrayerStartPacket packet, IPayloadContext ctx) {
        ctx.enqueueWork(() -> ClientDist.run(() -> () ->
                com.otectus.runic_gods.client.ClientPacketHooks.handlePrayerStart(
                        packet.startServerTick, packet.durationTicks)));
    }

    public long getStartServerTick() {
        return startServerTick;
    }

    public int getDurationTicks() {
        return durationTicks;
    }
}
