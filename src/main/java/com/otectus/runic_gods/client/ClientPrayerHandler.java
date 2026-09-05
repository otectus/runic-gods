package com.otectus.runic_gods.client;

import com.otectus.runic_gods.network.PrayerEndPacket;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/**
 * Client-side prayer state. The bar is interpolated locally from the shared
 * game time so the server only has to send a start, an end, and an occasional
 * reconcile instead of a packet per tick.
 */
@OnlyIn(Dist.CLIENT)
public class ClientPrayerHandler {
    private static boolean isPraying = false;
    private static long startGameTick = 0L;
    private static int durationTicks = 0;
    private static float reconciledProgress = 0.0f;
    private static int reconciledRemainingSeconds = 0;

    public static void handlePrayerStart(long startServerTick, int duration) {
        isPraying = true;
        startGameTick = startServerTick;
        durationTicks = Math.max(1, duration);
        reconciledProgress = 0.0f;
        reconciledRemainingSeconds = duration / 20;
    }

    public static void handlePrayerProgress(boolean praying, float prog, int remaining) {
        if (!praying) {
            reset();
            return;
        }
        isPraying = true;
        reconciledProgress = prog;
        reconciledRemainingSeconds = remaining;
        // Re-anchor the interpolation so the bar snaps to the authoritative value.
        if (durationTicks > 0) {
            startGameTick = gameTime() - (long) (prog * durationTicks);
        }
    }

    public static void handlePrayerEnd(PrayerEndPacket.Reason reason) {
        reset();
    }

    public static boolean isPraying() {
        return isPraying;
    }

    public static float getProgress() {
        if (!isPraying) {
            return 0.0f;
        }
        if (durationTicks <= 0) {
            return reconciledProgress;
        }
        long elapsed = gameTime() - startGameTick;
        if (elapsed <= 0) {
            return 0.0f;
        }
        return Math.min(1.0f, (float) elapsed / durationTicks);
    }

    public static int getRemainingSeconds() {
        if (!isPraying) {
            return 0;
        }
        if (durationTicks <= 0) {
            return reconciledRemainingSeconds;
        }
        long remainingTicks = durationTicks - (gameTime() - startGameTick);
        if (remainingTicks <= 0) {
            return 0;
        }
        return (int) ((remainingTicks + 19) / 20);
    }

    public static void reset() {
        isPraying = false;
        startGameTick = 0L;
        durationTicks = 0;
        reconciledProgress = 0.0f;
        reconciledRemainingSeconds = 0;
    }

    /** Client game time; the server keeps it in sync, so start ticks are comparable. */
    private static long gameTime() {
        var level = Minecraft.getInstance().level;
        return level == null ? 0L : level.getGameTime();
    }
}
