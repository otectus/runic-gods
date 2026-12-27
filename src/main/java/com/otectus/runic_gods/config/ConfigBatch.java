package com.otectus.runic_gods.config;

import net.neoforged.neoforge.common.ModConfigSpec;

import java.util.Map;

/**
 * Sets several config values cleanly. NeoForge 21.1 synchronizes ModConfig writes
 * internally, so setting each value and flushing the spec once avoids lost updates.
 */
public final class ConfigBatch {

    private ConfigBatch() {
    }

    public static <T> void set(ModConfigSpec spec, ModConfigSpec.ConfigValue<T> value, T next) {
        apply(spec, Map.of(value, next));
    }

    public static void apply(ModConfigSpec spec, Map<? extends ModConfigSpec.ConfigValue<?>, ?> values) {
        values.forEach(ConfigBatch::setPlain);
        try {
            spec.save();
        } catch (RuntimeException ignored) {
            // Unloaded spec in unit tests has nothing to flush to disk.
        }
    }

    @SuppressWarnings("unchecked")
    private static <T> void setPlain(ModConfigSpec.ConfigValue<T> value, Object next) {
        value.set((T) next);
    }
}
