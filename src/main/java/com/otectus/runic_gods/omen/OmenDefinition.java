package com.otectus.runic_gods.omen;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.util.RunicIds;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;
import java.util.Optional;

/**
 * Datapack definition of a Divine Omen or World Manifestation under
 * {@code data/<ns>/runic_gods/omens/<path>.json}.
 */
public record OmenDefinition(
        ResourceLocation id,
        @Nullable ResourceLocation godId,
        Scope scope,
        Category category,
        int minTier,
        int durationTicks,
        long cooldownTicks,
        boolean peacefulSafe,
        @Nullable ResourceLocation effectId,
        int effectAmplifier,
        float favorBonus,
        String titleKey,
        String messageKey
) {
    public enum Scope {
        PERSONAL, WORLD;

        public static Scope parse(String raw) {
            return "world".equalsIgnoreCase(raw) ? WORLD : PERSONAL;
        }
    }

    public enum Category {
        MANIFESTATION, PILGRIMAGE_CALL, RIVALRY_OMEN, ATONEMENT_CALL;

        public String key() {
            return name().toLowerCase(Locale.ROOT);
        }

        public static Category parse(String raw) {
            if (raw == null) return MANIFESTATION;
            for (Category c : values()) {
                if (c.name().equalsIgnoreCase(raw)) return c;
            }
            return MANIFESTATION;
        }
    }

    public static Optional<OmenDefinition> fromJson(ResourceLocation id, JsonElement raw) {
        if (raw == null || !raw.isJsonObject()) {
            RunicGodsMod.LOGGER.error("runic_gods omen {}: expected JSON object", id);
            return Optional.empty();
        }
        JsonObject obj = raw.getAsJsonObject();
        ResourceLocation godId = null;
        if (obj.has("god_id") && obj.get("god_id").isJsonPrimitive() && !obj.get("god_id").getAsString().isBlank()) {
            godId = RunicIds.tryResolve(obj.get("god_id").getAsString(), id.getNamespace()).orElse(null);
            if (godId == null) {
                RunicGodsMod.LOGGER.error("runic_gods omen {}: invalid god_id '{}'", id, obj.get("god_id").getAsString());
                return Optional.empty();
            }
        }
        Scope scope = Scope.parse(str(obj, "scope", "personal"));
        Category category = Category.parse(str(obj, "category", "manifestation"));
        int minTier = Math.max(0, Math.min(4, intVal(obj, "min_tier", 1)));
        int duration = Math.max(100, Math.min(72_000, intVal(obj, "duration_ticks", 2400)));
        long cooldown = Math.max(1200L, longVal(obj, "cooldown_ticks", 36_000L));
        boolean peacefulSafe = boolVal(obj, "peaceful_safe", true);
        ResourceLocation effectId = null;
        String effRaw = str(obj, "effect_id", "");
        if (!effRaw.isBlank()) {
            effectId = ResourceLocation.tryParse(effRaw);
            if (effectId == null) {
                RunicGodsMod.LOGGER.error("runic_gods omen {}: invalid effect_id '{}'", id, effRaw);
                return Optional.empty();
            }
        }
        int amp = Math.max(0, Math.min(3, intVal(obj, "effect_amplifier", 0)));
        float favorBonus = Math.max(0.0f, Math.min(10.0f, floatVal(obj, "favor_bonus", 0.0f)));
        String titleKey = str(obj, "title_key", "runic_gods.omen." + id.getPath() + ".title");
        String msgKey = str(obj, "message_key", "runic_gods.omen." + id.getPath() + ".msg");
        return Optional.of(new OmenDefinition(id, godId, scope, category, minTier, duration, cooldown,
                peacefulSafe, effectId, amp, favorBonus, titleKey, msgKey));
    }

    private static String str(JsonObject o, String k, String def) {
        return o.has(k) && o.get(k).isJsonPrimitive() ? o.get(k).getAsString() : def;
    }

    private static int intVal(JsonObject o, String k, int def) {
        return o.has(k) && o.get(k).isJsonPrimitive() ? o.get(k).getAsInt() : def;
    }

    private static long longVal(JsonObject o, String k, long def) {
        return o.has(k) && o.get(k).isJsonPrimitive() ? o.get(k).getAsLong() : def;
    }

    private static float floatVal(JsonObject o, String k, float def) {
        return o.has(k) && o.get(k).isJsonPrimitive() ? o.get(k).getAsFloat() : def;
    }

    private static boolean boolVal(JsonObject o, String k, boolean def) {
        return o.has(k) && o.get(k).isJsonPrimitive() ? o.get(k).getAsBoolean() : def;
    }
}
