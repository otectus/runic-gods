package com.otectus.runic_gods.network;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.util.ClientDist;
import com.otectus.runic_gods.vfx.CosmeticCategory;
import com.otectus.runic_gods.vfx.VfxBounds;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.Objects;

public record CosmeticParticlesPacket(CosmeticCategory category, boolean ring, int owner, ParticleOptions particle,
                                      Vec3 center, float size, float speed, int count) implements CustomPacketPayload {

    public static final Type<CosmeticParticlesPacket> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, "cosmetic_particles"));
    public static final StreamCodec<RegistryFriendlyByteBuf, CosmeticParticlesPacket> STREAM_CODEC =
            StreamCodec.of((buf, msg) -> encode(msg, buf), CosmeticParticlesPacket::decode);

    public static final int MAX_COUNT = 128;

    public CosmeticParticlesPacket {
        Objects.requireNonNull(category);
        Objects.requireNonNull(particle);
        VfxBounds.position(center.x, center.y, center.z);
        if (!Float.isFinite(size) || size < 0 || size > VfxBounds.MAX_RADIUS || !Float.isFinite(speed)
                || Math.abs(speed) > 4 || count < 0 || count > MAX_COUNT) {
            throw new IllegalArgumentException("Invalid cosmetic particle extent");
        }
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void encode(CosmeticParticlesPacket packet, RegistryFriendlyByteBuf buf) {
        buf.writeEnum(packet.category);
        buf.writeBoolean(packet.ring);
        buf.writeVarInt(packet.owner);
        buf.writeDouble(packet.center.x);
        buf.writeDouble(packet.center.y);
        buf.writeDouble(packet.center.z);
        buf.writeFloat(packet.size);
        buf.writeFloat(packet.speed);
        buf.writeVarInt(packet.count);
        ParticleTypes.STREAM_CODEC.encode(buf, packet.particle);
    }

    public static CosmeticParticlesPacket decode(RegistryFriendlyByteBuf buf) {
        CosmeticCategory category = buf.readEnum(CosmeticCategory.class);
        boolean ring = buf.readBoolean();
        int owner = buf.readVarInt();
        Vec3 center = new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble());
        float size = buf.readFloat();
        float speed = buf.readFloat();
        int count = PacketLimits.count(buf.readVarInt(), MAX_COUNT, "cosmetic particle");
        ParticleOptions particle = ParticleTypes.STREAM_CODEC.decode(buf);
        return new CosmeticParticlesPacket(category, ring, owner, particle, center, size, speed, count);
    }

    public static void handle(CosmeticParticlesPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> ClientDist.run(() -> () ->
                com.otectus.runic_gods.client.vfx.CosmeticParticleHandler.accept(packet)));
    }
}
