package com.otectus.runic_gods.network;

import com.otectus.runic_gods.vfx.CosmeticCategory;
import com.otectus.runic_gods.vfx.VfxBounds;
import io.netty.handler.codec.DecoderException;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.Objects;
import java.util.function.Supplier;

/**
 * One decorative particle burst or ring, expanded on each client under that
 * client's own switches, particle tier and shared budget - where a vanilla
 * particle packet would bypass all three. {@code count} is the burst's
 * particles or the ring's points; {@code size} is the burst's spread or the
 * ring's radius.
 */
public record CosmeticParticlesPacket(CosmeticCategory category, boolean ring, int owner, ParticleOptions particle,
                                      Vec3 center, float size, float speed, int count) {

    /** The most particles one burst or ring may ask for. */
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

    public static void encode(CosmeticParticlesPacket packet, FriendlyByteBuf buf) {
        buf.writeEnum(packet.category);
        buf.writeBoolean(packet.ring);
        buf.writeVarInt(packet.owner);
        buf.writeId(BuiltInRegistries.PARTICLE_TYPE, packet.particle.getType());
        buf.writeDouble(packet.center.x);
        buf.writeDouble(packet.center.y);
        buf.writeDouble(packet.center.z);
        buf.writeFloat(packet.size);
        buf.writeFloat(packet.speed);
        buf.writeVarInt(packet.count);
        packet.particle.writeToNetwork(buf);
    }

    public static CosmeticParticlesPacket decode(FriendlyByteBuf buf) {
        CosmeticCategory category = buf.readEnum(CosmeticCategory.class);
        boolean ring = buf.readBoolean();
        int owner = buf.readVarInt();
        ParticleType<?> type = buf.readById(BuiltInRegistries.PARTICLE_TYPE);
        if (type == null) {
            throw new DecoderException("Unknown particle type in a cosmetic burst");
        }
        Vec3 center = new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble());
        float size = buf.readFloat();
        float speed = buf.readFloat();
        int count = PacketLimits.count(buf.readVarInt(), MAX_COUNT, "cosmetic particle");
        return new CosmeticParticlesPacket(category, ring, owner, read(type, buf), center, size, speed, count);
    }

    private static <T extends ParticleOptions> T read(ParticleType<T> type, FriendlyByteBuf buf) {
        return type.getDeserializer().fromNetwork(type, buf);
    }

    public static void handle(CosmeticParticlesPacket packet, Supplier<NetworkEvent.Context> context) {
        context.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                com.otectus.runic_gods.client.vfx.CosmeticParticleHandler.accept(packet)));
        context.get().setPacketHandled(true);
    }
}
