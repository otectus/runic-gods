package com.otectus.runic_gods.network;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Synchronizes an active in-world ceremony at a Monument or Sacred Altar to nearby clients. */
public record CeremonySyncPacket(
        BlockPos altarPos,
        String godId,
        ItemStack displayStack,
        int elapsedTicks,
        int totalTicks,
        boolean active
) {
    public static void encode(CeremonySyncPacket msg, FriendlyByteBuf buf) {
        buf.writeBlockPos(msg.altarPos);
        buf.writeUtf(msg.godId == null ? "" : msg.godId, 128);
        buf.writeItem(msg.displayStack == null ? ItemStack.EMPTY : msg.displayStack);
        buf.writeVarInt(Math.max(0, msg.elapsedTicks));
        buf.writeVarInt(Math.max(0, msg.totalTicks));
        buf.writeBoolean(msg.active);
    }

    public static CeremonySyncPacket decode(FriendlyByteBuf buf) {
        BlockPos pos = buf.readBlockPos();
        String godId = buf.readUtf(128);
        ItemStack stack = buf.readItem();
        int elapsed = Math.max(0, buf.readVarInt());
        int total = Math.max(0, buf.readVarInt());
        boolean active = buf.readBoolean();
        return new CeremonySyncPacket(pos, godId, stack, elapsed, total, active);
    }

    public static void handle(CeremonySyncPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                com.otectus.runic_gods.client.ClientCeremonyCache.apply(msg)));
        ctx.get().setPacketHandled(true);
    }
}
