package com.otectus.runic_gods.data.loader;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.otectus.runic_gods.RunicGodsMod;
import net.minecraft.resources.ResourceLocation;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.BiFunction;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Build-then-swap parsing for one datapack directory. Nothing is published from
 * here: the caller collects every directory's result and hands them to the
 * single commit in RunicGodsDataManager, so a failure in the last directory
 * still leaves the previous snapshot intact.
 */
public final class RunicGodsJsonLoader {
    /** Matches the {@code key '<name>'} fragment the definition parsers put in their messages. */
    private static final Pattern KEY_IN_MESSAGE = Pattern.compile("key '([^']+)'");

    private RunicGodsJsonLoader() {
    }

    /** Parsed contents of one directory, plus how many files failed to parse. */
    public record Parsed<T>(Map<ResourceLocation, T> values, int errors) {
    }

    public static <T> Parsed<T> parseAll(String typeName,
                                         Map<ResourceLocation, JsonElement> jsonMap,
                                         BiFunction<ResourceLocation, JsonObject, Optional<T>> parser) {
        RunicGodsMod.LOGGER.info("[RunicGods] {} reload listener applying — found {} raw JSON entries", typeName, jsonMap.size());

        Map<ResourceLocation, T> parsed = new HashMap<>();
        int errors = 0;

        for (Map.Entry<ResourceLocation, JsonElement> entry : jsonMap.entrySet()) {
            ResourceLocation location = entry.getKey();
            JsonElement element = entry.getValue();

            if (element == null || !element.isJsonObject()) {
                RunicGodsMod.LOGGER.warn("Skipping {} {}: not a JSON object", typeName, location);
                errors++;
                continue;
            }
            JsonObject json = element.getAsJsonObject();
            try {
                Optional<T> value = parser.apply(location, json);
                if (value.isPresent()) {
                    parsed.put(location, value.get());
                    RunicGodsMod.LOGGER.info("[RunicGods] Parsed {} '{}'", typeName, location);
                } else {
                    RunicGodsMod.LOGGER.warn("[RunicGods] Parsing {} '{}' returned empty", typeName, location);
                    errors++;
                }
            } catch (Exception ex) {
                // One bad file is skipped, never the whole reload
                RunicGodsMod.LOGGER.error("runic_gods data: [ERROR] {} | {} | {}",
                        location, failedKey(typeName, ex), ex.getMessage());
                RunicGodsMod.LOGGER.debug("[RunicGods] Parse failure for {} {}", typeName, location, ex);
                errors++;
            }
        }

        RunicGodsMod.LOGGER.info("[RunicGods] Loaded {} {} definitions ({} errors)", parsed.size(), typeName, errors);
        return new Parsed<>(Map.copyOf(parsed), errors);
    }

    /**
     * Pulls the offending key out of a parse exception message of the form
     * {@code ... key 'weapon_id': ...}, so the log line names a field rather than
     * just the file. Falls back to the definition type when there is no key.
     */
    private static String failedKey(String typeName, Exception ex) {
        String message = ex.getMessage();
        if (message != null) {
            Matcher matcher = KEY_IN_MESSAGE.matcher(message);
            if (matcher.find()) {
                return matcher.group(1);
            }
        }
        return typeName;
    }
}
