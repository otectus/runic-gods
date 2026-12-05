package com.otectus.runic_gods.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * Sent once when a prayer session begins. The client interpolates the progress
 * bar from the shared game time, so the periodic {@link PrayerProgressPacket}
 * is only needed as a reconcile.
 */
public class PrayerStartPacket {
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

    public static void handle(PrayerStartPacket packet, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                com.otectus.runic_gods.client.ClientPacketHooks.handlePrayerStart(
                        packet.startServerTick, packet.durationTicks)));
        ctx.get().setPacketHandled(true);
    }

    public long getStartServerTick() {
        return startServerTick;
    }

    public int getDurationTicks() {
        return durationTicks;
    }
}
