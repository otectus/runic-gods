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
 * Sent once when a prayer session stops, either because the player broke it off
 * or because it ran to completion. Clears the client-side prayer state.
 */
public class PrayerEndPacket implements CustomPacketPayload {
    public static final Type<PrayerEndPacket> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, "prayer_end"));
    public static final StreamCodec<RegistryFriendlyByteBuf, PrayerEndPacket> STREAM_CODEC =
            StreamCodec.of((buf, msg) -> encode(msg, buf), PrayerEndPacket::decode);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }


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

    public static void handle(PrayerEndPacket packet, IPayloadContext ctx) {
        ctx.enqueueWork(() -> ClientDist.run(() -> () ->
                com.otectus.runic_gods.client.ClientPacketHooks.handlePrayerEnd(packet.reason)));
    }

    public Reason getReason() {
        return reason;
    }
}
