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
 * One-shot visual effect packet sent from server to nearby clients during boss events.
 * Used for camera shake and screen vignette effects.
 */
public class BossVisualEffectPacket implements CustomPacketPayload {
    public static final Type<BossVisualEffectPacket> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, "boss_visual_effect"));
    public static final StreamCodec<RegistryFriendlyByteBuf, BossVisualEffectPacket> STREAM_CODEC =
            StreamCodec.of((buf, msg) -> encode(msg, buf), BossVisualEffectPacket::decode);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }


    public enum EffectType {
        CAMERA_SHAKE_LIGHT,
        CAMERA_SHAKE_HEAVY,
        ENRAGE_FLASH,
        DEATH_FLASH
    }

    private final EffectType effectType;
    private final double originX, originY, originZ;
    private final String domain;

    public BossVisualEffectPacket(EffectType effectType, double x, double y, double z) {
        this(effectType, x, y, z, "");
    }

    public BossVisualEffectPacket(EffectType effectType, double x, double y, double z, String domain) {
        com.otectus.runic_gods.vfx.VfxBounds.position(x, y, z);
        java.util.Objects.requireNonNull(effectType);
        this.effectType = effectType;
        this.originX = x;
        this.originY = y;
        this.originZ = z;
        this.domain = com.otectus.runic_gods.vfx.VfxBounds.text(domain, PacketLimits.DOMAIN);
    }

    public static void encode(BossVisualEffectPacket msg, FriendlyByteBuf buf) {
        buf.writeEnum(msg.effectType);
        buf.writeDouble(msg.originX);
        buf.writeDouble(msg.originY);
        buf.writeDouble(msg.originZ);
        buf.writeUtf(msg.domain, PacketLimits.DOMAIN);
    }

    public static BossVisualEffectPacket decode(FriendlyByteBuf buf) {
        EffectType type = buf.readEnum(EffectType.class);
        double x = buf.readDouble();
        double y = buf.readDouble();
        double z = buf.readDouble();
        String domain = buf.readUtf(PacketLimits.DOMAIN);
        return new BossVisualEffectPacket(type, x, y, z, domain);
    }

    public static void handle(BossVisualEffectPacket msg, IPayloadContext ctx) {
        ctx.enqueueWork(() -> ClientDist.run(() -> () ->
                com.otectus.runic_gods.client.ClientPacketHooks.handleBossVisualEffect(
                        msg.effectType, msg.originX, msg.originY, msg.originZ, msg.domain)));
    }
}
