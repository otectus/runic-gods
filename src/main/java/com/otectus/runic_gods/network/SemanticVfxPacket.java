package com.otectus.runic_gods.network;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.util.ClientDist;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import com.otectus.runic_gods.vfx.VfxBounds;
import com.otectus.runic_gods.vfx.VfxEvent;
import com.otectus.runic_gods.vfx.VfxShape;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.phys.Vec3;
import java.util.Objects;

/** One bounded descriptor expands deterministically into an entire effect on each client. */
public record SemanticVfxPacket(int ownerId, String god, String domain, String ability, String state,
        VfxEvent event, VfxShape shape, Vec3 origin, Vec3 target, float radius,
        int durationTicks, long seed, boolean interruptible) implements CustomPacketPayload {
    public static final Type<SemanticVfxPacket> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, "semantic_vfx"));
    public static final StreamCodec<RegistryFriendlyByteBuf, SemanticVfxPacket> STREAM_CODEC =
            StreamCodec.of((buf, msg) -> encode(msg, buf), SemanticVfxPacket::decode);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public SemanticVfxPacket {
        god = VfxBounds.text(god, 256);
        domain = VfxBounds.text(domain, 64);
        ability = VfxBounds.text(ability, 128);
        state = VfxBounds.text(state, 32);
        Objects.requireNonNull(event);
        Objects.requireNonNull(shape);
        VfxBounds.position(origin.x, origin.y, origin.z);
        VfxBounds.position(target.x, target.y, target.z);
        VfxBounds.extent(radius, durationTicks);
        if (origin.distanceToSqr(target) > 128 * 128) throw new IllegalArgumentException("Visual target too distant");
    }

    public static void encode(SemanticVfxPacket packet, FriendlyByteBuf buf) {
        buf.writeVarInt(packet.ownerId);
        buf.writeUtf(packet.god, 256); buf.writeUtf(packet.domain, 64);
        buf.writeUtf(packet.ability, 128); buf.writeUtf(packet.state, 32);
        buf.writeEnum(packet.event); buf.writeEnum(packet.shape);
        buf.writeDouble(packet.origin.x); buf.writeDouble(packet.origin.y); buf.writeDouble(packet.origin.z);
        buf.writeFloat((float) (packet.target.x - packet.origin.x));
        buf.writeFloat((float) (packet.target.y - packet.origin.y));
        buf.writeFloat((float) (packet.target.z - packet.origin.z));
        buf.writeFloat(packet.radius); buf.writeVarInt(packet.durationTicks);
        buf.writeLong(packet.seed); buf.writeBoolean(packet.interruptible);
    }

    public static SemanticVfxPacket decode(FriendlyByteBuf buf) {
        int owner = buf.readVarInt();
        String god = buf.readUtf(256), domain = buf.readUtf(64), ability = buf.readUtf(128), state = buf.readUtf(32);
        VfxEvent event = buf.readEnum(VfxEvent.class);
        VfxShape shape = buf.readEnum(VfxShape.class);
        Vec3 origin = new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble());
        Vec3 target = origin.add(buf.readFloat(), buf.readFloat(), buf.readFloat());
        return new SemanticVfxPacket(owner, god, domain, ability, state, event, shape,
                origin, target, buf.readFloat(), buf.readVarInt(), buf.readLong(), buf.readBoolean());
    }

    public static void handle(SemanticVfxPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> ClientDist.run(() -> () ->
                com.otectus.runic_gods.client.vfx.DivineVfxEngine.accept(packet)));
    }
}
