package com.otectus.runic_gods.client.codex;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A reading position is a content unit, so a new layout reopens at the same content. */
class CodexLayoutTest {

    private static CodexLayout.Page page(int... units) {
        CodexLayout.Row[] rows = new CodexLayout.Row[units.length];
        for (int i = 0; i < units.length; i++) rows[i] = new CodexLayout.GapRow(4, units[i]);
        return new CodexLayout.Page(List.of(rows));
    }

    @Test
    void pageOfFindsThePageHoldingAUnit() {
        List<CodexLayout.Page> pages = List.of(page(0, 1, 2), page(2, 3), page(4, 5, 6), page(7));
        assertEquals(0, CodexLayout.pageOf(pages, 0));
        assertEquals(0, CodexLayout.pageOf(pages, 1));
        // A unit split across pages reopens on the page where its rows continue.
        assertEquals(1, CodexLayout.pageOf(pages, 2));
        assertEquals(1, CodexLayout.pageOf(pages, 3));
        assertEquals(2, CodexLayout.pageOf(pages, 6));
        assertEquals(3, CodexLayout.pageOf(pages, 99));
        assertEquals(0, CodexLayout.pageOf(List.of(), 5));
    }

    @Test
    void largerTextWrapsNarrowerAndStepsTallerLines() {
        CodexLayout.Metrics normal = CodexLayout.Metrics.NORMAL;
        assertEquals(180, normal.wrapWidth(180));
        assertEquals(CodexLayout.LINE, normal.lineHeight());
        CodexLayout.Metrics large = new CodexLayout.Metrics(1.5f, 0);
        assertEquals(120, large.wrapWidth(180));
        assertTrue(large.lineHeight() >= Math.ceil(CodexLayout.LINE * 1.5), "line height grows with the text");
        assertEquals(1f, new CodexLayout.Metrics(0.5f, 9).textScale(), "text never shrinks below the book's size");
    }
}
