package com.otectus.runic_gods.network;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.util.ClientDist;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import net.minecraft.network.FriendlyByteBuf;


public class PrayerProgressPacket implements CustomPacketPayload {
    public static final Type<PrayerProgressPacket> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, "prayer_progress"));
    public static final StreamCodec<RegistryFriendlyByteBuf, PrayerProgressPacket> STREAM_CODEC =
            StreamCodec.of((buf, msg) -> encode(msg, buf), PrayerProgressPacket::decode);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    private final boolean isPraying;
    private final float progress;
    private final int remainingSeconds;

    public PrayerProgressPacket(boolean isPraying, float progress, int remainingSeconds) {
        this.isPraying = isPraying;
        this.progress = progress;
        this.remainingSeconds = remainingSeconds;
    }

    public static void encode(PrayerProgressPacket packet, FriendlyByteBuf buf) {
        buf.writeBoolean(packet.isPraying);
        buf.writeFloat(packet.progress);
        buf.writeInt(packet.remainingSeconds);
    }

    public static PrayerProgressPacket decode(FriendlyByteBuf buf) {
        boolean isPraying = buf.readBoolean();
        float progress = PacketLimits.finite(buf.readFloat(), 0, 1, "prayer progress");
        int remainingSeconds = PacketLimits.count(buf.readInt(), 3600000, "prayer seconds");
        return new PrayerProgressPacket(isPraying, progress, remainingSeconds);
    }

    public static void handle(PrayerProgressPacket packet, IPayloadContext ctx) {
        ctx.enqueueWork(() -> ClientDist.run(() -> () ->
                com.otectus.runic_gods.client.ClientPacketHooks.handlePrayerProgress(
                        packet.isPraying, packet.progress, packet.remainingSeconds)));
    }

    public boolean isPraying() {
        return isPraying;
    }

    public float getProgress() {
        return progress;
    }

    public int getRemainingSeconds() {
        return remainingSeconds;
    }
}
