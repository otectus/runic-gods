package com.otectus.runic_gods.network;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.status.StatusService;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class StatusRequestPacket implements CustomPacketPayload {

    public static final Type<StatusRequestPacket> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, "status_request"));
    public static final StreamCodec<RegistryFriendlyByteBuf, StatusRequestPacket> STREAM_CODEC =
            StreamCodec.of((buf, msg) -> encode(msg, buf), StatusRequestPacket::decode);

    public static final long MIN_INTERVAL_TICKS = 10L;
    private static final Map<UUID, Long> LAST = new ConcurrentHashMap<>();

    private final boolean open;

    public StatusRequestPacket(boolean open) {
        this.open = open;
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void encode(StatusRequestPacket msg, FriendlyByteBuf buf) {
        buf.writeBoolean(msg.open);
    }

    public static StatusRequestPacket decode(FriendlyByteBuf buf) {
        return new StatusRequestPacket(buf.readBoolean());
    }

    public static void handle(StatusRequestPacket msg, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer player && allowed(player)) {
                ModNetwork.sendToPlayer(player, new StatusSnapshotPacket(StatusService.build(player), msg.open));
            }
        });
    }

    static boolean allowed(ServerPlayer player) {
        long now = player.serverLevel().getGameTime();
        Long last = LAST.get(player.getUUID());
        if (last != null && now - last < MIN_INTERVAL_TICKS && now >= last) {
            return false;
        }
        LAST.put(player.getUUID(), now);
        return true;
    }

    public static void forget(UUID player) {
        LAST.remove(player);
    }

    public static void clearAll() {
        LAST.clear();
    }
}
