package com.otectus.runic_gods.network;

import com.otectus.runic_gods.status.StatusSnapshot;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** One player's own status, and whether it should open the status screen or only refresh it. */
public class StatusSnapshotPacket {

    private final StatusSnapshot snapshot;
    private final boolean open;

    public StatusSnapshotPacket(StatusSnapshot snapshot, boolean open) {
        this.snapshot = snapshot;
        this.open = open;
    }

    public static void encode(StatusSnapshotPacket msg, FriendlyByteBuf buf) {
        buf.writeBoolean(msg.open);
        msg.snapshot.encode(buf);
    }

    public static StatusSnapshotPacket decode(FriendlyByteBuf buf) {
        boolean open = buf.readBoolean();
        return new StatusSnapshotPacket(StatusSnapshot.decode(buf), open);
    }

    public static void handle(StatusSnapshotPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                com.otectus.runic_gods.client.ClientPacketHooks.handleStatus(msg.snapshot, msg.open)));
        ctx.get().setPacketHandled(true);
    }
}
