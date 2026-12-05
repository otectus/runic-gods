package com.otectus.runic_gods.vfx;

import com.google.gson.JsonObject;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** Immutable authored presentation. Shape/radius/timing are deliberately absent: the server owns those. */
public record VfxProfile(Style base, Map<String, Style> overrides) {
    public enum Pattern { CONSTRUCTION, CLOCK, WAR, GRID, SOUL, ARCANE, FRACTURE, LIFE }
    public record Style(Pattern pattern, int color, int accent, int count, int lifetime, float scale, float opacity) {}
    public static final Style FALLBACK = new Style(Pattern.ARCANE, 0xB7B8E5, 0xE7ECFA, 12, 20, .12f, .55f);

    public VfxProfile { overrides = Map.copyOf(overrides); }

    public Style resolve(String ability, String state, VfxEvent event) {
        Style result = overrides.get("ability:" + ability + "/event:" + event.name().toLowerCase(Locale.ROOT));
        if (result == null) result = overrides.get("ability:" + ability);
        // Preserve resource packs using the original generic weapon selector.
        if (result == null && ability.startsWith("weapon/")) {
            result = overrides.get("ability:weapon/event:" + event.name().toLowerCase(Locale.ROOT));
            if (result == null) result = overrides.get("ability:weapon");
        }
        if (result == null) result = overrides.get("state:" + state.toLowerCase(Locale.ROOT) + "/event:" + event.name().toLowerCase(Locale.ROOT));
        if (result == null) result = overrides.get("event:" + event.name().toLowerCase(Locale.ROOT));
        if (result == null) result = overrides.get("state:" + state.toLowerCase(Locale.ROOT));
        return result == null ? base : result;
    }

    public static VfxProfile parse(JsonObject json) {
        Style base = style(json, FALLBACK);
        Map<String, Style> overrides = new HashMap<>();
        if (json.has("overrides")) {
            JsonObject entries = json.getAsJsonObject("overrides");
            if (entries.size() > 128) throw new IllegalArgumentException("Too many VFX overrides");
            entries.entrySet().forEach(entry -> {
                String selector = entry.getKey();
                if (selector.length() > 192 || !selector.matches("(?:ability|event|state):[a-z0-9_:/.-]+")) {
                    throw new IllegalArgumentException("Invalid VFX selector: " + selector);
                }
                overrides.put(selector, style(entry.getValue().getAsJsonObject(), base));
            });
        }
        return new VfxProfile(base, overrides);
    }

    private static Style style(JsonObject json, Style defaults) {
        Pattern pattern = json.has("pattern") ? Pattern.valueOf(json.get("pattern").getAsString().toUpperCase(Locale.ROOT)) : defaults.pattern;
        return new Style(pattern, color(json, "color", defaults.color), color(json, "accent", defaults.accent),
                (int) number(json, "particle_count", defaults.count, 0, 64),
                (int) number(json, "lifetime_ticks", defaults.lifetime, 4, 40),
                number(json, "scale", defaults.scale, .025f, .3f),
                number(json, "opacity", defaults.opacity, .05f, .65f));
    }

    private static float number(JsonObject json, String key, float fallback, float min, float max) {
        if (!json.has(key)) return fallback;
        float value = json.get(key).getAsFloat();
        if (!Float.isFinite(value) || value < min || value > max) throw new IllegalArgumentException("Invalid VFX " + key);
        if ((key.equals("particle_count") || key.equals("lifetime_ticks")) && value != Math.floor(value)) {
            throw new IllegalArgumentException("VFX " + key + " must be an integer");
        }
        return value;
    }

    private static int color(JsonObject json, String key, int fallback) {
        if (!json.has(key)) return fallback;
        String value = json.get(key).getAsString();
        if (!value.matches("#[0-9a-fA-F]{6}")) throw new IllegalArgumentException("Invalid VFX " + key);
        return Integer.parseInt(value.substring(1), 16);
    }
}
