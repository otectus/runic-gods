package com.otectus.runic_gods.codex;

import com.otectus.runic_gods.network.CodexPagePacket;
import com.otectus.runic_gods.network.CodexRequestPacket;
import io.netty.buffer.Unpooled;
import net.minecraft.ChatFormatting;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * A server-written codex page survives the wire with every line's kind and
 * styling, a page is never longer than its bound in either direction, and a
 * subject longer than its bound is refused.
 */
class CodexPacketTest {

    private static FriendlyByteBuf buf() {
        return new FriendlyByteBuf(Unpooled.buffer());
    }

    @Test
    void aPageRoundTripsWithItsKindsAndStyles() {
        UUID session = UUID.randomUUID();
        List<CodexLine> lines = List.of(
                CodexLine.title(Component.literal("Aurex").withStyle(ChatFormatting.BOLD)),
                CodexLine.header(Component.translatable("runic_gods.codex.gen.patron.section.worship")),
                CodexLine.text(Component.translatable("runic_gods.codex.gen.patron.prayer", "12", "1", "5m 0s")),
                CodexLine.note(Component.literal("a note")),
                CodexLine.gap());
        FriendlyByteBuf buf = buf();
        try {
            CodexPagePacket.encode(new CodexPagePacket(session, 7L, "patron:runic_gods:aurex", lines), buf);
            CodexPagePacket decoded = CodexPagePacket.decode(buf);
            assertEquals(session, decoded.session());
            assertEquals(7L, decoded.revision());
            assertEquals("patron:runic_gods:aurex", decoded.subject());
            assertEquals(lines, decoded.lines());
        } finally {
            buf.release();
        }
    }

    @Test
    void aPageIsCappedAtItsBoundAndAnOversizedCountIsRefused() {
        List<CodexLine> many = new ArrayList<>();
        for (int i = 0; i < CodexService.MAX_LINES + 20; i++) {
            many.add(CodexLine.text(Component.literal("line " + i)));
        }
        CodexPagePacket packet = new CodexPagePacket(UUID.randomUUID(), 1L, CodexService.WORLD, many);
        assertEquals(CodexService.MAX_LINES, packet.lines().size());

        FriendlyByteBuf forged = buf();
        try {
            forged.writeUUID(UUID.randomUUID());
            forged.writeLong(1L);
            forged.writeUtf(CodexService.WORLD);
            forged.writeVarInt(CodexService.MAX_LINES + 1);
            assertThrows(IllegalArgumentException.class, () -> CodexPagePacket.decode(forged));
        } finally {
            forged.release();
        }
    }

    @Test
    void aRequestRoundTripsAndAnOversizedSubjectIsRefused() {
        FriendlyByteBuf buf = buf();
        try {
            CodexRequestPacket.encode(new CodexRequestPacket("world"), buf);
            assertEquals("world", CodexRequestPacket.decode(buf).subject());
        } finally {
            buf.release();
        }
        FriendlyByteBuf oversized = buf();
        try {
            oversized.writeUtf("x".repeat(CodexService.MAX_SUBJECT + 1));
            assertThrows(RuntimeException.class, () -> CodexRequestPacket.decode(oversized));
        } finally {
            oversized.release();
        }
    }
}
