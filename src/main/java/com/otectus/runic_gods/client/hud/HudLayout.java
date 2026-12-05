package com.otectus.runic_gods.client.hud;

import com.otectus.runic_gods.config.HudAnchor;

/**
 * Where an overlay goes. Pure arithmetic in GUI pixels, with no client
 * classes, so the rule that no overlay leaves the screen - whatever the
 * anchor, offset, scale or text length - is unit tested.
 */
public final class HudLayout {

    /** Kept clear at every screen edge. */
    public static final int EDGE = 2;
    /** The smallest scale a panel shrinks to so that all of it fits. */
    public static final float MIN_SCALE = 0.25f;

    public record Box(int x, int y, int width, int height) {
        public int right() {
            return x + width;
        }

        public int bottom() {
            return y + height;
        }
    }

    private HudLayout() {
    }

    /** A box of {@code width} by {@code height} at a corner, pushed in by the offsets and kept on screen. */
    public static Box anchored(int screenWidth, int screenHeight, int width, int height, HudAnchor anchor,
                               int offsetX, int offsetY) {
        int x = anchor.right() ? screenWidth - width - offsetX : offsetX;
        int y = anchor.bottom() ? screenHeight - height - offsetY : offsetY;
        return new Box(clamp(x, screenWidth, width), clamp(y, screenHeight, height), width, height);
    }

    /** A box centred on {@code centerX} with its top at {@code top}, kept on screen. */
    public static Box centered(int screenWidth, int screenHeight, int width, int height, int centerX, int top) {
        return new Box(clamp(centerX - width / 2, screenWidth, width), clamp(top, screenHeight, height), width, height);
    }

    /** The widest text that fits beside the panel padding, never more than {@code preferred}. */
    public static int textWidth(int screenWidth, int padding, int preferred) {
        return Math.max(24, Math.min(preferred, screenWidth - 2 * EDGE - 2 * padding));
    }

    /**
     * The scale at which a panel {@code height} pixels tall (measured at {@code scale}) fits a
     * screen {@code guiHeight} pixels tall: the wanted scale when it already fits.
     */
    public static float fitScale(float scale, int guiHeight, int height) {
        float room = guiHeight / scale - 2f * EDGE;
        if (height <= room || height <= 0) {
            return scale;
        }
        return Math.max(MIN_SCALE, scale * room / height);
    }

    /** {@code position} moved so that {@code [position, position + size)} stays inside the screen. */
    public static int clamp(int position, int screen, int size) {
        int max = screen - size - EDGE;
        if (max < EDGE) {
            return Math.max(0, (screen - size) / 2);
        }
        return Math.max(EDGE, Math.min(max, position));
    }
}
