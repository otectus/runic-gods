package com.otectus.runic_gods.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * Sent once when a prayer session stops, either because the player broke it off
 * or because it ran to completion. Clears the client-side prayer state.
 */
public class PrayerEndPacket {

    public enum Reason {
        CANCEL,
        COMPLETE
    }

    private final Reason reason;

    public PrayerEndPacket(Reason reason) {
        this.reason = reason;
    }

    public static void encode(PrayerEndPacket packet, FriendlyByteBuf buf) {
        buf.writeEnum(packet.reason);
    }

    public static PrayerEndPacket decode(FriendlyByteBuf buf) {
        return new PrayerEndPacket(buf.readEnum(Reason.class));
    }

    public static void handle(PrayerEndPacket packet, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                com.otectus.runic_gods.client.ClientPacketHooks.handlePrayerEnd(packet.reason)));
        ctx.get().setPacketHandled(true);
    }

    public Reason getReason() {
        return reason;
    }
}
