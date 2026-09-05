package com.otectus.runic_gods.network;

import com.otectus.runic_gods.capability.BlessingState;
import com.otectus.runic_gods.capability.DivineTier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public class SyncDivinityPacket {
    private final String godId;
    private final float favor;
    private final BlessingState blessingState;
    private final DivineTier currentTier;
    private final long lastOfferingEpochMs;
    private final long lastPrayerEpochMs;
    private final int scarCount;
    private final float totalHealthReduction;

    public SyncDivinityPacket(String godId, float favor, BlessingState blessingState,
                               DivineTier currentTier, long lastOfferingEpochMs, long lastPrayerEpochMs,
                               int scarCount, float totalHealthReduction) {
        this.godId = godId;
        this.favor = favor;
        this.blessingState = blessingState;
        this.currentTier = currentTier;
        this.lastOfferingEpochMs = lastOfferingEpochMs;
        this.lastPrayerEpochMs = lastPrayerEpochMs;
        this.scarCount = scarCount;
        this.totalHealthReduction = totalHealthReduction;
    }

    public static void encode(SyncDivinityPacket packet, FriendlyByteBuf buf) {
        buf.writeBoolean(packet.godId != null);
        if (packet.godId != null) {
            buf.writeUtf(packet.godId);
        }
        buf.writeFloat(packet.favor);
        buf.writeEnum(packet.blessingState);
        buf.writeEnum(packet.currentTier);
        buf.writeLong(packet.lastOfferingEpochMs);
        buf.writeLong(packet.lastPrayerEpochMs);
        buf.writeVarInt(packet.scarCount);
        buf.writeFloat(packet.totalHealthReduction);
    }

    public static SyncDivinityPacket decode(FriendlyByteBuf buf) {
        String godId = buf.readBoolean() ? buf.readUtf() : null;
        float favor = buf.readFloat();
        BlessingState blessingState = buf.readEnum(BlessingState.class);
        DivineTier currentTier = buf.readEnum(DivineTier.class);
        long lastOfferingEpochMs = buf.readLong();
        long lastPrayerEpochMs = buf.readLong();
        int scarCount = buf.readVarInt();
        float totalHealthReduction = buf.readFloat();
        return new SyncDivinityPacket(godId, favor, blessingState, currentTier,
                lastOfferingEpochMs, lastPrayerEpochMs, scarCount, totalHealthReduction);
    }

    public static void handle(SyncDivinityPacket packet, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                com.otectus.runic_gods.client.ClientPacketHooks.handleDivinity(
                        packet.godId, packet.favor, packet.blessingState, packet.currentTier,
                        packet.lastOfferingEpochMs, packet.lastPrayerEpochMs,
                        packet.scarCount, packet.totalHealthReduction)));
        ctx.get().setPacketHandled(true);
    }
}
