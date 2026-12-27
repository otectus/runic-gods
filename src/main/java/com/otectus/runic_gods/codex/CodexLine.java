package com.otectus.runic_gods.codex;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;

/**
 * One line of a page the server writes for the codex. The kind tells the book
 * how to set it - a heading starts on a page with room beneath it, a note is
 * set in a quieter ink - so the server decides the words and the client only
 * the layout.
 */
public record CodexLine(Kind kind, Component text) {

    public enum Kind {
        /** The page's name, once at the top. */
        TITLE,
        /** A section heading. */
        HEADER,
        /** Ordinary prose. */
        TEXT,
        /** A detail or a caveat, set apart from the prose. */
        NOTE,
        /** An empty line between paragraphs. */
        GAP
    }

    public static CodexLine title(Component text) {
        return new CodexLine(Kind.TITLE, text);
    }

    public static CodexLine header(Component text) {
        return new CodexLine(Kind.HEADER, text);
    }

    public static CodexLine text(Component text) {
        return new CodexLine(Kind.TEXT, text);
    }

    public static CodexLine note(Component text) {
        return new CodexLine(Kind.NOTE, text);
    }

    public static CodexLine gap() {
        return new CodexLine(Kind.GAP, Component.empty());
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeEnum(kind);
        buf.writeUtf(Component.Serializer.toJson(text, net.minecraft.core.RegistryAccess.EMPTY), 262144);
    }

    public static CodexLine decode(FriendlyByteBuf buf) {
        Kind kind = buf.readEnum(Kind.class);
        Component parsed = Component.Serializer.fromJson(buf.readUtf(262144), net.minecraft.core.RegistryAccess.EMPTY);
        return new CodexLine(kind, parsed != null ? parsed : Component.empty());
    }
}
