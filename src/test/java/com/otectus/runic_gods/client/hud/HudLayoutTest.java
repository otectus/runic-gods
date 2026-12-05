package com.otectus.runic_gods.client.hud;

import com.otectus.runic_gods.config.HudAnchor;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * No overlay leaves the screen: every anchor, offset extreme, panel size and
 * scale, down to the smallest normal GUI (320 x 240).
 */
class HudLayoutTest {

    private static final int[][] SCREENS = {{320, 240}, {427, 240}, {480, 270}, {640, 360}, {960, 540}, {1920, 1080}};
    private static final int[] OFFSETS = {0, 4, 37, 500, 2000};

    @Test
    void anchoredPanelsStayInsideEveryScreen() {
        for (int[] screen : SCREENS) {
            for (float scale : new float[]{0.5f, 1f, 2f}) {
                int width = (int) (screen[0] / scale);
                int height = (int) (screen[1] / scale);
                for (HudAnchor anchor : HudAnchor.values()) {
                    for (int offsetX : OFFSETS) {
                        for (int offsetY : OFFSETS) {
                            for (int[] panel : new int[][]{{86, 40}, {226, 120}, {width, 30}, {width + 50, height + 50}}) {
                                HudLayout.Box box = HudLayout.anchored(width, height, panel[0], panel[1], anchor, offsetX, offsetY);
                                if (panel[0] <= width - 2 * HudLayout.EDGE) {
                                    assertTrue(box.x() >= HudLayout.EDGE && box.right() <= width - HudLayout.EDGE,
                                            "x " + box + " in " + width + " " + anchor + " " + offsetX);
                                } else {
                                    assertTrue(box.x() >= 0, "an oversized panel still starts on screen: " + box);
                                }
                                if (panel[1] <= height - 2 * HudLayout.EDGE) {
                                    assertTrue(box.y() >= HudLayout.EDGE && box.bottom() <= height - HudLayout.EDGE,
                                            "y " + box + " in " + height + " " + anchor + " " + offsetY);
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    @Test
    void offsetsStillMoveThePanelWhereThereIsRoom() {
        HudLayout.Box topLeft = HudLayout.anchored(320, 240, 90, 40, HudAnchor.TOP_LEFT, 4, 4);
        assertEquals(4, topLeft.x());
        assertEquals(4, topLeft.y());
        HudLayout.Box bottomRight = HudLayout.anchored(320, 240, 90, 40, HudAnchor.BOTTOM_RIGHT, 10, 20);
        assertEquals(320 - 90 - 10, bottomRight.x());
        assertEquals(240 - 40 - 20, bottomRight.y());
    }

    @Test
    void aPanelTooTallIsDrawnSmallerToFit() {
        assertEquals(1f, HudLayout.fitScale(1f, 240, 120));
        float fitted = HudLayout.fitScale(2f, 240, 200);
        assertTrue(fitted < 2f);
        assertTrue(200 * fitted <= 240 - 2 * HudLayout.EDGE * fitted + 0.01f, "fitted " + fitted);
        assertEquals(HudLayout.MIN_SCALE, HudLayout.fitScale(1f, 240, 100_000));
    }

    @Test
    void centredBoxesStayOnScreen() {
        for (int offset : new int[]{-2000, -100, 0, 100, 2000}) {
            HudLayout.Box box = HudLayout.centered(320, 240, 186, 18, 160 + offset, 240 - 32 + offset);
            assertTrue(box.x() >= HudLayout.EDGE && box.right() <= 320 - HudLayout.EDGE, box.toString());
            assertTrue(box.y() >= HudLayout.EDGE && box.bottom() <= 240 - HudLayout.EDGE, box.toString());
        }
    }

    @Test
    void textWrapsWithinTheScreen() {
        assertEquals(220, HudLayout.textWidth(1000, 3, 220));
        assertEquals(320 - 2 * HudLayout.EDGE - 6, HudLayout.textWidth(320, 3, 400));
    }
}
