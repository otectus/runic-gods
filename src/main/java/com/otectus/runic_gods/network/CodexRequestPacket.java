package com.otectus.runic_gods.network;

import com.otectus.runic_gods.codex.CodexService;
import com.otectus.runic_gods.data.DisplaySnapshot;
import com.otectus.runic_gods.status.StatusService;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * A codex asking for a page only the server can write: the world's rules or
 * one god's reference. The pages are public, so the request carries nothing
 * the server trusts beyond its subject; it is answered at most four times a
 * second per player, and anything faster is dropped (the client asks again
 * while the page is still open).
 */
public class CodexRequestPacket {

    public static final long MIN_INTERVAL_TICKS = 5L;
    private static final Map<UUID, Long> LAST = new ConcurrentHashMap<>();

    private final String subject;

    public CodexRequestPacket(String subject) {
        this.subject = subject;
    }

    public String subject() {
        return subject;
    }

    public static void encode(CodexRequestPacket msg, FriendlyByteBuf buf) {
        buf.writeUtf(msg.subject, CodexService.MAX_SUBJECT);
    }

    public static CodexRequestPacket decode(FriendlyByteBuf buf) {
        return new CodexRequestPacket(buf.readUtf(CodexService.MAX_SUBJECT));
    }

    public static void handle(CodexRequestPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer player = ctx.get().getSender();
        ctx.get().enqueueWork(() -> {
            if (player != null && player.getServer() != null && allowed(player)) {
                ModNetwork.sendToPlayer(player, new CodexPagePacket(StatusService.SESSION,
                        DisplaySnapshot.current().revision(), msg.subject,
                        CodexService.compose(player.getServer(), msg.subject)));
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
