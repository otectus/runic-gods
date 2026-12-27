package com.otectus.runic_gods.network;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.util.ClientDist;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import com.otectus.runic_gods.status.StatusSnapshot;
import net.minecraft.network.FriendlyByteBuf;


/** One player's own status, and whether it should open the status screen or only refresh it. */
public class StatusSnapshotPacket implements CustomPacketPayload {
    public static final Type<StatusSnapshotPacket> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, "status_snapshot"));
    public static final StreamCodec<RegistryFriendlyByteBuf, StatusSnapshotPacket> STREAM_CODEC =
            StreamCodec.of((buf, msg) -> encode(msg, buf), StatusSnapshotPacket::decode);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }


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

    public static void handle(StatusSnapshotPacket msg, IPayloadContext ctx) {
        ctx.enqueueWork(() -> ClientDist.run(() -> () ->
                com.otectus.runic_gods.client.ClientPacketHooks.handleStatus(msg.snapshot, msg.open)));
    }
}
