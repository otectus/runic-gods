package com.otectus.runic_gods.network;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.util.ClientDist;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Synchronizes an active in-world ceremony at a Monument or Sacred Altar to nearby clients. */
public record CeremonySyncPacket(
        BlockPos altarPos,
        String godId,
        ItemStack displayStack,
        int elapsedTicks,
        int totalTicks,
        boolean active
) implements CustomPacketPayload {

    public static final Type<CeremonySyncPacket> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, "ceremony_sync"));
    public static final StreamCodec<RegistryFriendlyByteBuf, CeremonySyncPacket> STREAM_CODEC =
            StreamCodec.of((buf, msg) -> encode(msg, buf), CeremonySyncPacket::decode);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void encode(CeremonySyncPacket msg, RegistryFriendlyByteBuf buf) {
        buf.writeBlockPos(msg.altarPos);
        buf.writeUtf(msg.godId == null ? "" : msg.godId, 128);
        ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, msg.displayStack == null ? ItemStack.EMPTY : msg.displayStack);
        buf.writeVarInt(Math.max(0, msg.elapsedTicks));
        buf.writeVarInt(Math.max(0, msg.totalTicks));
        buf.writeBoolean(msg.active);
    }

    public static CeremonySyncPacket decode(RegistryFriendlyByteBuf buf) {
        BlockPos pos = buf.readBlockPos();
        String godId = buf.readUtf(128);
        ItemStack stack = ItemStack.OPTIONAL_STREAM_CODEC.decode(buf);
        int elapsed = Math.max(0, buf.readVarInt());
        int total = Math.max(0, buf.readVarInt());
        boolean active = buf.readBoolean();
        return new CeremonySyncPacket(pos, godId, stack, elapsed, total, active);
    }

    public static void handle(CeremonySyncPacket msg, IPayloadContext ctx) {
        ctx.enqueueWork(() -> ClientDist.run(() -> () ->
                com.otectus.runic_gods.client.ClientCeremonyCache.apply(msg)));
    }
}
