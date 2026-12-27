package com.otectus.runic_gods.network;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.util.ClientDist;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import com.otectus.runic_gods.capability.BlessingState;
import com.otectus.runic_gods.capability.DivineTier;
import net.minecraft.network.FriendlyByteBuf;


public class SyncDivinityPacket implements CustomPacketPayload {
    public static final Type<SyncDivinityPacket> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, "sync_divinity"));
    public static final StreamCodec<RegistryFriendlyByteBuf, SyncDivinityPacket> STREAM_CODEC =
            StreamCodec.of((buf, msg) -> encode(msg, buf), SyncDivinityPacket::decode);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    private final String godId;
    private final float favor;
    private final BlessingState blessingState;
    private final DivineTier currentTier;
    private final long lastOfferingEpochMs;
    private final long lastPrayerEpochMs;
    private final int scarCount;
    private final float totalHealthReduction;
    private final com.otectus.runic_gods.status.HudState hud;

    public SyncDivinityPacket(String godId, float favor, BlessingState blessingState,
                               DivineTier currentTier, long lastOfferingEpochMs, long lastPrayerEpochMs,
                               int scarCount, float totalHealthReduction) {
        this(godId, favor, blessingState, currentTier, lastOfferingEpochMs, lastPrayerEpochMs, scarCount,
                totalHealthReduction, com.otectus.runic_gods.status.HudState.NONE);
    }

    public SyncDivinityPacket(String godId, float favor, BlessingState blessingState,
                               DivineTier currentTier, long lastOfferingEpochMs, long lastPrayerEpochMs,
                               int scarCount, float totalHealthReduction, com.otectus.runic_gods.status.HudState hud) {
        this.hud = hud;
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
            buf.writeUtf(packet.godId, PacketLimits.ID);
        }
        buf.writeFloat(packet.favor);
        buf.writeEnum(packet.blessingState);
        buf.writeEnum(packet.currentTier);
        buf.writeLong(packet.lastOfferingEpochMs);
        buf.writeLong(packet.lastPrayerEpochMs);
        buf.writeVarInt(packet.scarCount);
        buf.writeFloat(packet.totalHealthReduction);
        packet.hud.encode(buf);
    }

    public static SyncDivinityPacket decode(FriendlyByteBuf buf) {
        String godId = buf.readBoolean() ? buf.readUtf(PacketLimits.ID) : null;
        // Packs may raise a god's cap well past 100; the bound matches the validator's ceiling.
        float favor = PacketLimits.finite(buf.readFloat(), 0, 100000, "favor");
        BlessingState blessingState = buf.readEnum(BlessingState.class);
        DivineTier currentTier = buf.readEnum(DivineTier.class);
        long lastOfferingEpochMs = buf.readLong();
        long lastPrayerEpochMs = buf.readLong();
        int scarCount = PacketLimits.count(buf.readVarInt(), 10000, "scar");
        float totalHealthReduction = PacketLimits.finite(buf.readFloat(), 0, 100000, "health reduction");
        com.otectus.runic_gods.status.HudState hud = com.otectus.runic_gods.status.HudState.decode(buf);
        return new SyncDivinityPacket(godId, favor, blessingState, currentTier,
                lastOfferingEpochMs, lastPrayerEpochMs, scarCount, totalHealthReduction, hud);
    }

    public static void handle(SyncDivinityPacket packet, IPayloadContext ctx) {
        ctx.enqueueWork(() -> ClientDist.run(() -> () ->
                com.otectus.runic_gods.client.ClientPacketHooks.handleDivinity(
                        packet.godId, packet.favor, packet.blessingState, packet.currentTier,
                        packet.lastOfferingEpochMs, packet.lastPrayerEpochMs,
                        packet.scarCount, packet.totalHealthReduction, packet.hud)));
    }
}
