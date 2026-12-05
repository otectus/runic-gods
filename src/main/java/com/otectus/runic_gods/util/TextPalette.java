package com.otectus.runic_gods.util;

import net.minecraft.network.chat.MutableComponent;

/**
 * Text colours for information a player has to read: timers, penalties,
 * costs, instructions and ability numbers. Each one keeps at least 4.5:1
 * contrast against the darkened HUD backing at its default opacity, over
 * black and over white terrain alike, and against vanilla's tooltip
 * background. Vanilla's dark codes (dark red, dark purple, dark grey) fall to
 * about 2.5:1 there, so they are left to decoration. Common code: the server
 * composes status lines and tooltips with these colours.
 *
 * Colour is never the only cue: every state these colours mark also has its
 * own words.
 */
public final class TextPalette {

    /** A curse: its timer and its penalties. */
    public static final int CURSE = 0xE0A8FF;
    /** Something wrong or at stake: a running trial, halted blessings, recovery, a failure. */
    public static final int WARNING = 0xFF9090;
    /** Scars and atonement. */
    public static final int SCAR = 0xFFB3DE;
    /** Secondary detail on the HUD and in tooltips: numbers, waiting timers, inactive states. */
    public static final int DETAIL = 0xC0C0C0;
    /** Everyday text where white would shout; still well above the target. */
    public static final int SOFT = 0xE0E0E0;

    /** The HUD panel's backing colour, without alpha. */
    public static final int BACKING_RGB = 0x101018;
    /** The backing's default opacity: the lowest at which every colour above clears 4.5:1 over white. */
    public static final double DEFAULT_BACKING_OPACITY = 0.8;
    /** The project's target for normal informational text. */
    public static final double TARGET_CONTRAST = 4.5;

    private TextPalette() {
    }

    public static MutableComponent color(MutableComponent text, int rgb) {
        return text.withStyle(style -> style.withColor(rgb));
    }

    /** The HUD backing at {@code opacity} (0-1) as an ARGB fill colour. */
    public static int backing(double opacity) {
        int alpha = (int) Math.round(Math.max(0, Math.min(1, opacity)) * 255);
        return (alpha << 24) | BACKING_RGB;
    }

    /** {@code rgb} painted at {@code alpha} (0-1) over {@code under}, both 0xRRGGBB. */
    public static int composite(int rgb, int under, double alpha) {
        int out = 0;
        for (int shift = 16; shift >= 0; shift -= 8) {
            double top = (rgb >> shift) & 0xFF;
            double bottom = (under >> shift) & 0xFF;
            out |= (int) Math.round(top * alpha + bottom * (1 - alpha)) << shift;
        }
        return out;
    }

    /** WCAG relative luminance of a 0xRRGGBB colour. */
    public static double luminance(int rgb) {
        return 0.2126 * linear((rgb >> 16) & 0xFF) + 0.7152 * linear((rgb >> 8) & 0xFF) + 0.0722 * linear(rgb & 0xFF);
    }

    /** WCAG contrast ratio between two 0xRRGGBB colours, 1 to 21. */
    public static double contrast(int a, int b) {
        double la = luminance(a);
        double lb = luminance(b);
        return (Math.max(la, lb) + 0.05) / (Math.min(la, lb) + 0.05);
    }

    private static double linear(int channel) {
        double c = channel / 255.0;
        return c <= 0.04045 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4);
    }
}
