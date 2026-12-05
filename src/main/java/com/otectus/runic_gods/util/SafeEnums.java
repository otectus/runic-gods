package com.otectus.runic_gods.util;

import com.otectus.runic_gods.RunicGodsMod;

import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Enum parsing for datapack- and NBT-sourced strings. A typo in a god JSON must
 * degrade to a documented fallback, not take down the reload with an
 * IllegalArgumentException from {@code Enum.valueOf}.
 */
public final class SafeEnums {

    // Keyed on enum-name + raw value so one bad datapack does not spam the log
    // once per player per tick.
    private static final Set<String> WARNED = ConcurrentHashMap.newKeySet();

    private SafeEnums() {
    }

    public static <E extends Enum<E>> E parse(Class<E> type, String raw, E fallback) {
        if (raw == null || raw.isEmpty()) {
            return fallback;
        }
        try {
            return Enum.valueOf(type, raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            if (WARNED.add(type.getSimpleName() + "/" + raw)) {
                RunicGodsMod.LOGGER.warn("Unknown {} value '{}', falling back to {}",
                        type.getSimpleName(), raw, fallback);
            }
            return fallback;
        }
    }
}
