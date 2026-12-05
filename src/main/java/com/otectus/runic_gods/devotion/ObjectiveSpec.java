package com.otectus.runic_gods.devotion;

import com.google.gson.JsonObject;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

/**
 * One compiled devotion objective.
 *
 * @param category      objectives sharing a category share diminishing returns
 * @param favor         favor for one completion, before diminishing returns and the profile multiplier
 * @param goal          progress units one completion needs
 * @param cooldownTicks online ticks after a completion before progress counts again
 * @param windowTicks   online ticks before uncompleted progress and remembered kinds reset
 * @param repeatLimit   completions per four hours of play
 * @param durationTicks contract length in game ticks; zero for ordinary objectives
 * @param requires      a world condition the objective needs ({@code inventory_drops}), or null
 * @param fallback      what replaces this objective where its requirement is not met
 */
public record ObjectiveSpec(
        ResourceLocation god,
        String id,
        ObjectiveType type,
        String category,
        float favor,
        int goal,
        long cooldownTicks,
        long windowTicks,
        int repeatLimit,
        long durationTicks,
        JsonObject params,
        @Nullable String name,
        @Nullable String description,
        @Nullable String requires,
        @Nullable ObjectiveSpec fallback
) {
    /** The stable save key, e.g. {@code runic_gods:aurex/novel_equipment}. */
    public String key() {
        return god + "/" + id;
    }

    /** The translation key stem; {@code .name} and {@code .desc} are appended. */
    public String translationKey() {
        return "runic_gods.devotion." + god.getNamespace() + "." + god.getPath() + "." + id;
    }

    public int intParam(String key, int fallbackValue) {
        return params.has(key) && params.get(key).isJsonPrimitive() ? params.get(key).getAsInt() : fallbackValue;
    }

    public double doubleParam(String key, double fallbackValue) {
        return params.has(key) && params.get(key).isJsonPrimitive() ? params.get(key).getAsDouble() : fallbackValue;
    }

    public boolean boolParam(String key, boolean fallbackValue) {
        return params.has(key) && params.get(key).isJsonPrimitive() ? params.get(key).getAsBoolean() : fallbackValue;
    }

    @Nullable
    public String stringParam(String key) {
        return params.has(key) && params.get(key).isJsonPrimitive() ? params.get(key).getAsString() : null;
    }
}
