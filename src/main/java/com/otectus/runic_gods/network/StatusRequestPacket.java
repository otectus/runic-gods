package com.otectus.runic_gods.network;

import com.otectus.runic_gods.status.StatusService;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * A client asking for its own status: the status key, or the screen's
 * refresh. Answered at most twice a second per player; anything faster is
 * dropped, so the request cannot be used to make the server rebuild status in
 * a loop. It carries nothing the server trusts but the sender.
 */
public class StatusRequestPacket {

    public static final long MIN_INTERVAL_TICKS = 10L;
    private static final Map<UUID, Long> LAST = new ConcurrentHashMap<>();

    private final boolean open;

    public StatusRequestPacket(boolean open) {
        this.open = open;
    }

    public static void encode(StatusRequestPacket msg, FriendlyByteBuf buf) {
        buf.writeBoolean(msg.open);
    }

    public static StatusRequestPacket decode(FriendlyByteBuf buf) {
        return new StatusRequestPacket(buf.readBoolean());
    }

    public static void handle(StatusRequestPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer player = ctx.get().getSender();
        ctx.get().enqueueWork(() -> {
            if (player != null && allowed(player)) {
                ModNetwork.sendToPlayer(player, new StatusSnapshotPacket(StatusService.build(player), msg.open));
            }
        });
        ctx.get().setPacketHandled(true);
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

    /** Forgets a departed player. */
    public static void forget(UUID player) {
        LAST.remove(player);
    }

    public static void clearAll() {
        LAST.clear();
    }
}
