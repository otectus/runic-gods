package com.otectus.runic_gods.network;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.codex.CodexService;
import com.otectus.runic_gods.data.DisplaySnapshot;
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

public class CodexRequestPacket implements CustomPacketPayload {

    public static final Type<CodexRequestPacket> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, "codex_request"));
    public static final StreamCodec<RegistryFriendlyByteBuf, CodexRequestPacket> STREAM_CODEC =
            StreamCodec.of((buf, msg) -> encode(msg, buf), CodexRequestPacket::decode);

    public static final long MIN_INTERVAL_TICKS = 5L;
    private static final Map<UUID, Long> LAST = new ConcurrentHashMap<>();

    private final String subject;

    public CodexRequestPacket(String subject) {
        this.subject = subject;
    }

    public String subject() {
        return subject;
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void encode(CodexRequestPacket msg, FriendlyByteBuf buf) {
        buf.writeUtf(msg.subject, CodexService.MAX_SUBJECT);
    }

    public static CodexRequestPacket decode(FriendlyByteBuf buf) {
        return new CodexRequestPacket(buf.readUtf(CodexService.MAX_SUBJECT));
    }

    public static void handle(CodexRequestPacket msg, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer player && player.getServer() != null && allowed(player)) {
                ModNetwork.sendToPlayer(player, new CodexPagePacket(StatusService.SESSION,
                        DisplaySnapshot.current().revision(), msg.subject,
                        CodexService.compose(player.getServer(), msg.subject)));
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
