package com.otectus.runic_gods.util;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The readable palette keeps its promise: every colour clears the project's
 * 4.5:1 target against the HUD backing at its default opacity, over black and
 * over white terrain, and against vanilla's tooltip background - which the
 * dark vanilla codes it replaced do not.
 */
class TextPaletteTest {

    private static final Map<String, Integer> PALETTE = Map.of(
            "CURSE", TextPalette.CURSE, "WARNING", TextPalette.WARNING, "SCAR", TextPalette.SCAR,
            "DETAIL", TextPalette.DETAIL, "SOFT", TextPalette.SOFT, "WHITE", 0xFFFFFF,
            "GREEN", 0x55FF55, "YELLOW", 0xFFFF55, "GOLD", 0xFFAA00);
    /** Vanilla's tooltip fill, 0xF0100010, over the brightest and darkest worlds. */
    private static final int TOOLTIP = 0x100010;
    private static final double TOOLTIP_ALPHA = 0xF0 / 255.0;

    @Test
    void everyHudColourClearsTheTargetOverBlackAndWhiteTerrain() {
        int overWhite = TextPalette.composite(TextPalette.BACKING_RGB, 0xFFFFFF, TextPalette.DEFAULT_BACKING_OPACITY);
        int overBlack = TextPalette.composite(TextPalette.BACKING_RGB, 0x000000, TextPalette.DEFAULT_BACKING_OPACITY);
        PALETTE.forEach((name, rgb) -> {
            assertTrue(TextPalette.contrast(rgb, overWhite) >= TextPalette.TARGET_CONTRAST,
                    name + " over white: " + TextPalette.contrast(rgb, overWhite));
            assertTrue(TextPalette.contrast(rgb, overBlack) >= TextPalette.TARGET_CONTRAST,
                    name + " over black: " + TextPalette.contrast(rgb, overBlack));
        });
    }

    @Test
    void everyColourClearsTheTargetOnVanillaTooltips() {
        for (int world : new int[]{0x000000, 0xFFFFFF}) {
            int background = TextPalette.composite(TOOLTIP, world, TOOLTIP_ALPHA);
            PALETTE.forEach((name, rgb) -> assertTrue(TextPalette.contrast(rgb, background) >= TextPalette.TARGET_CONTRAST,
                    name + " on a tooltip: " + TextPalette.contrast(rgb, background)));
        }
    }

    @Test
    void theDarkVanillaCodesItReplacesFailTheTarget() {
        int overBlack = TextPalette.composite(TextPalette.BACKING_RGB, 0x000000, TextPalette.DEFAULT_BACKING_OPACITY);
        for (int dark : new int[]{0xAA0000, 0xAA00AA, 0x555555}) {
            assertTrue(TextPalette.contrast(dark, overBlack) < TextPalette.TARGET_CONTRAST, Integer.toHexString(dark));
        }
    }

    @Test
    void codexInkAndPageNumbersClearTheTargetOnParchment() {
        int parchment = 0xF1E6C7;
        // INK, NOTE (now also the page numbers), TITLE, HEADER, LINK_INK and LINK_HOVER from CodexLayout.
        for (int ink : new int[]{0x2E2014, 0x5C4E3E, 0x5A1010, 0x6B2A12, 0x223F66, 0x8A1A1A}) {
            assertTrue(TextPalette.contrast(ink, parchment) >= TextPalette.TARGET_CONTRAST, Integer.toHexString(ink));
        }
        // The page number colour it replaced did not.
        assertTrue(TextPalette.contrast(0x8C7A5B, parchment) < TextPalette.TARGET_CONTRAST);
    }

    @Test
    void contrastMatchesTheWcagDefinition() {
        assertEquals(21.0, TextPalette.contrast(0xFFFFFF, 0x000000), 0.01);
        assertEquals(1.0, TextPalette.contrast(0x777777, 0x777777), 0.0001);
        assertEquals(0x808080, TextPalette.composite(0xFFFFFF, 0x000000, 128 / 255.0));
        assertEquals(0xCC101018, TextPalette.backing(0.8));
    }
}
