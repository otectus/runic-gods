package com.otectus.runic_gods.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public class PrayerProgressPacket {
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

    public static void handle(PrayerProgressPacket packet, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                com.otectus.runic_gods.client.ClientPacketHooks.handlePrayerProgress(
                        packet.isPraying, packet.progress, packet.remainingSeconds)
            );
        });
        ctx.get().setPacketHandled(true);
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
