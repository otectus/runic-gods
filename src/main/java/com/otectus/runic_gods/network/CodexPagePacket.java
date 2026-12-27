package com.otectus.runic_gods.network;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.util.ClientDist;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import com.otectus.runic_gods.codex.CodexLine;
import com.otectus.runic_gods.codex.CodexService;
import net.minecraft.network.FriendlyByteBuf;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * One server-written codex page. {@code session} and {@code revision} are the
 * server run and data generation it was written for, so a page from before a
 * reload or a reconnect is never shown as current.
 */
public class CodexPagePacket implements CustomPacketPayload {
    public static final Type<CodexPagePacket> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, "codex_page"));
    public static final StreamCodec<RegistryFriendlyByteBuf, CodexPagePacket> STREAM_CODEC =
            StreamCodec.of((buf, msg) -> encode(msg, buf), CodexPagePacket::decode);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }


    private final UUID session;
    private final long revision;
    private final String subject;
    private final List<CodexLine> lines;

    public CodexPagePacket(UUID session, long revision, String subject, List<CodexLine> lines) {
        this.session = session;
        this.revision = revision;
        this.subject = subject;
        this.lines = List.copyOf(lines.subList(0, Math.min(lines.size(), CodexService.MAX_LINES)));
    }

    public UUID session() {
        return session;
    }

    public long revision() {
        return revision;
    }

    public String subject() {
        return subject;
    }

    public List<CodexLine> lines() {
        return lines;
    }

    public static void encode(CodexPagePacket msg, FriendlyByteBuf buf) {
        buf.writeUUID(msg.session);
        buf.writeLong(msg.revision);
        buf.writeUtf(msg.subject, CodexService.MAX_SUBJECT);
        buf.writeVarInt(msg.lines.size());
        for (CodexLine line : msg.lines) {
            line.encode(buf);
        }
    }

    public static CodexPagePacket decode(FriendlyByteBuf buf) {
        UUID session = buf.readUUID();
        long revision = buf.readLong();
        String subject = buf.readUtf(CodexService.MAX_SUBJECT);
        int count = buf.readVarInt();
        if (count < 0 || count > CodexService.MAX_LINES) {
            throw new IllegalArgumentException("codex page has " + count + " lines");
        }
        List<CodexLine> lines = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            lines.add(CodexLine.decode(buf));
        }
        return new CodexPagePacket(session, revision, subject, lines);
    }

    public static void handle(CodexPagePacket msg, IPayloadContext ctx) {
        ctx.enqueueWork(() -> ClientDist.run(() -> () ->
                com.otectus.runic_gods.client.ClientPacketHooks.handleCodexPage(msg.session, msg.revision,
                        msg.subject, msg.lines)));
    }
}
