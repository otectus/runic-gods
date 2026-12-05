package com.otectus.runic_gods.item.ability;

import com.google.gson.JsonObject;

/**
 * Data-driven definition of a divine weapon ability, loaded from god JSON.
 * Contains the ability type, display info, cooldown, and type-specific parameters.
 */
public record DivineAbilityDefinition(
        String type,
        String name,
        String description,
        int cooldownTicks,
        JsonObject parameters
) {
    private static final java.util.Set<String> NUMERIC_KEYS = java.util.Set.of("radius", "arrival_radius", "spread",
            "range", "target_range", "max_distance", "distance", "count", "hit_count", "knockback", "damage",
            "damage_per_hit", "arrival_damage", "sacrifice_health", "lifetime_ticks", "duration", "duration_ticks",
            "amplifier", "fire_seconds", "mark_duration_ticks");
    private static final java.util.Set<String> INTEGER_KEYS = java.util.Set.of("count", "hit_count", "lifetime_ticks",
            "duration", "duration_ticks", "amplifier", "fire_seconds", "mark_duration_ticks");
    public static DivineAbilityDefinition fromJson(JsonObject json) {
        if (json == null) return null;

        String type = json.has("type") ? json.get("type").getAsString() : "";
        String name = json.has("name") ? json.get("name").getAsString() : "Unknown Ability";
        String description = json.has("description") ? json.get("description").getAsString() : "";
        int cooldownTicks = json.has("cooldown_ticks") ? json.get("cooldown_ticks").getAsInt() : 200;
        JsonObject parameters = json.has("parameters") ? json.getAsJsonObject("parameters") : new JsonObject();
        if (type.isBlank() || type.length() > 64) throw new com.google.gson.JsonParseException("Invalid key 'weapon_ability.type'");
        if (cooldownTicks < 1 || cooldownTicks > 72000) throw new com.google.gson.JsonParseException("Invalid key 'weapon_ability.cooldown_ticks': expected 1..72000");
        validateParameters(parameters);
        return new DivineAbilityDefinition(type, name, description, cooldownTicks, parameters.deepCopy());
    }

    private static void validateParameters(JsonObject parameters) {
        if (parameters.size() > 64) throw new com.google.gson.JsonParseException("Too many weapon ability parameters");
        for (var entry : parameters.entrySet()) {
            var value = entry.getValue();
            String key = entry.getKey();
            if (NUMERIC_KEYS.contains(key) && (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()))
                throw new com.google.gson.JsonParseException("Expected number for weapon " + key);
            if (java.util.Set.of("sound", "entity_type", "id", "key").contains(key)) {
                if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()) {
                    throw new com.google.gson.JsonParseException("Expected string for weapon " + key);
                }
                String text = value.getAsString();
                if (key.equals("key")) {
                    if (text.isBlank() || text.length() > 64 || text.endsWith("_expiry"))
                        throw new com.google.gson.JsonParseException("Invalid weapon flag key");
                } else if (text.length() > 256 || net.minecraft.resources.ResourceLocation.tryParse(text) == null) {
                    throw new com.google.gson.JsonParseException("Invalid resource identifier for weapon " + key);
                }
            }
            if (key.equals("value") && (!value.isJsonPrimitive() || value.getAsString().length() > 256))
                throw new com.google.gson.JsonParseException("Expected bounded scalar weapon flag value");
            if (key.equals("requires_hostile") && (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isBoolean()))
                throw new com.google.gson.JsonParseException("Expected boolean for weapon requires_hostile");
            if (java.util.Set.of("effects", "self_effects", "arrival_effects", "nbt_flags").contains(key)
                    && !value.isJsonArray())
                throw new com.google.gson.JsonParseException("Expected array for weapon " + key);
            if (value.isJsonPrimitive() && value.getAsJsonPrimitive().isNumber()) {
                double number = value.getAsDouble();
                if (INTEGER_KEYS.contains(key) && number != Math.floor(number))
                    throw new com.google.gson.JsonParseException("Expected integer for weapon " + key);
                double limit = switch (entry.getKey()) {
                    case "radius", "arrival_radius", "spread" -> 32;
                    case "range", "target_range", "max_distance", "distance" -> 64;
                    case "count", "hit_count" -> 8;
                    case "knockback" -> 4;
                    case "damage", "damage_per_hit", "arrival_damage", "sacrifice_health" -> 100;
                    default -> 72000;
                };
                if (!Double.isFinite(number) || number < 0 || number > limit)
                    throw new com.google.gson.JsonParseException("Invalid key 'weapon_ability.parameters." + entry.getKey() + "'");
            }
            if (value.isJsonArray()) {
                if (value.getAsJsonArray().size() > 16) throw new com.google.gson.JsonParseException("Too many entries for weapon " + entry.getKey());
                for (var child : value.getAsJsonArray()) {
                    if (!child.isJsonObject()) throw new com.google.gson.JsonParseException("Expected weapon effect object");
                    validateParameters(child.getAsJsonObject());
                }
            }
        }
    }
}
