package com.otectus.runic_gods.util;

import com.google.gson.JsonElement;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;

/**
 * Named duration values for datapack content.
 *
 * Schema 3 content writes durations with a unit - {@code "45s"}, {@code "20m"},
 * {@code "24h"}, {@code "7d"} or {@code "600t"} for ticks - so a number can no
 * longer be misread as seconds when it meant ticks. A bare number is the legacy
 * schema-2 form and means seconds; the compiler accepts it with a warning.
 */
public final class Durations {

    /** One parsed duration, always held in ticks (1 tick = 50 ms). */
    public record Parsed(long ticks, boolean legacyNumber) {
        public long millis() {
            return ticks * 50L;
        }

        public long seconds() {
            return ticks / 20L;
        }
    }

    private Durations() {
    }

    /**
     * @return the parsed duration, or null when the value is malformed, negative
     *         or larger than {@code maxTicks}
     */
    @Nullable
    public static Parsed parse(@Nullable JsonElement element, long maxTicks) {
        if (element == null || element.isJsonNull() || !element.isJsonPrimitive()) {
            return null;
        }
        if (element.getAsJsonPrimitive().isNumber()) {
            double seconds = element.getAsDouble();
            if (!Double.isFinite(seconds) || seconds < 0) {
                return null;
            }
            long ticks = Math.round(seconds * 20.0);
            return ticks > maxTicks ? null : new Parsed(ticks, true);
        }
        Long ticks = parseText(element.getAsString());
        return ticks == null || ticks > maxTicks ? null : new Parsed(ticks, false);
    }

    /** {@code "20m"} to ticks, or null when malformed. */
    @Nullable
    public static Long parseText(@Nullable String raw) {
        if (raw == null) {
            return null;
        }
        String text = raw.trim().toLowerCase(Locale.ROOT);
        if (text.length() < 2) {
            return null;
        }
        char unit = text.charAt(text.length() - 1);
        double factor = switch (unit) {
            case 't' -> 1.0;
            case 's' -> 20.0;
            case 'm' -> 20.0 * 60.0;
            case 'h' -> 20.0 * 3600.0;
            case 'd' -> 20.0 * 86400.0;
            default -> -1.0;
        };
        if (factor < 0) {
            return null;
        }
        try {
            double value = Double.parseDouble(text.substring(0, text.length() - 1));
            if (!Double.isFinite(value) || value < 0) {
                return null;
            }
            double ticks = value * factor;
            return ticks > Long.MAX_VALUE / 2 ? null : Math.round(ticks);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** The canonical text form of a tick count, used when documenting migrated values. */
    public static String format(long ticks) {
        if (ticks % (20L * 86400L) == 0 && ticks > 0) return ticks / (20L * 86400L) + "d";
        if (ticks % (20L * 3600L) == 0 && ticks > 0) return ticks / (20L * 3600L) + "h";
        if (ticks % (20L * 60L) == 0 && ticks > 0) return ticks / (20L * 60L) + "m";
        if (ticks % 20L == 0) return ticks / 20L + "s";
        return ticks + "t";
    }
}
