package com.otectus.runic_gods.data;

import com.google.gson.JsonObject;

/** Bounds for extension parameters that feed spatial searches, loops and lifetimes. */
public final class CombatParameters {
    private CombatParameters() {}

    public static double maximum(String key) {
        if (key.endsWith("_count") || key.endsWith("_cap")
                || (key.endsWith("_max") && !key.contains("interval") && !key.contains("cooldown"))) return 32;
        if (key.contains("radius") || key.contains("range") || key.endsWith("_distance")) return 128;
        if (key.endsWith("_mult") || key.endsWith("_multiplier")) return 10;
        if (key.endsWith("_percent") || key.endsWith("_chance")) return 1;
        if (key.endsWith("_lift") || key.endsWith("_knockback")) return 8;
        return 72000;
    }

    public static double read(JsonObject json, String key, double fallback) {
        if (json == null || !json.has(key)) return fallback;
        try {
            double value = json.get(key).getAsDouble();
            return Double.isFinite(value) ? Math.max(0, Math.min(maximum(key), value)) : fallback;
        } catch (RuntimeException error) { return fallback; }
    }
}
