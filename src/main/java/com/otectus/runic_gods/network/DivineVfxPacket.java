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
 * General-purpose visual effect packet for divine gameplay events.
 * Sent from server to client to trigger particle bursts and screen effects.
 */
public class DivineVfxPacket implements CustomPacketPayload {
    public static final Type<DivineVfxPacket> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, "divine_vfx"));
    public static final StreamCodec<RegistryFriendlyByteBuf, DivineVfxPacket> STREAM_CODEC =
            StreamCodec.of((buf, msg) -> encode(msg, buf), DivineVfxPacket::decode);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }


    public enum VfxType {
        OFFERING_ACCEPTED,
        BINDING_COMPLETE,
        TIER_UP,
        APOSTASY_COMPLETE,
        APOSTASY_TRIAL_START,
        PRAYER_COMPLETE,
        CURSE_LIFTED
    }

    private final VfxType type;
    private final double x, y, z;
    private final String domain;
    private final int intensity;

    public DivineVfxPacket(VfxType type, double x, double y, double z, String domain, int intensity) {
        com.otectus.runic_gods.vfx.VfxBounds.position(x, y, z);
        java.util.Objects.requireNonNull(type);
        if (intensity < 0 || intensity > 1000) throw new IllegalArgumentException("Invalid divine VFX intensity");
        this.type = type;
        this.x = x;
        this.y = y;
        this.z = z;
        this.domain = com.otectus.runic_gods.vfx.VfxBounds.text(domain, 64);
        this.intensity = intensity;
    }

    public static void encode(DivineVfxPacket msg, FriendlyByteBuf buf) {
        buf.writeEnum(msg.type);
        buf.writeDouble(msg.x);
        buf.writeDouble(msg.y);
        buf.writeDouble(msg.z);
        buf.writeUtf(msg.domain, 64);
        buf.writeVarInt(msg.intensity);
    }

    public static DivineVfxPacket decode(FriendlyByteBuf buf) {
        VfxType type = buf.readEnum(VfxType.class);
        double x = buf.readDouble();
        double y = buf.readDouble();
        double z = buf.readDouble();
        String domain = buf.readUtf(64);
        int intensity = buf.readVarInt();
        return new DivineVfxPacket(type, x, y, z, domain, intensity);
    }

    public static void handle(DivineVfxPacket msg, IPayloadContext ctx) {
        ctx.enqueueWork(() -> ClientDist.run(() -> () ->
                com.otectus.runic_gods.client.ClientPacketHooks.handleDivineVfx(
                        msg.type, msg.x, msg.y, msg.z, msg.domain, msg.intensity)));
    }
}
