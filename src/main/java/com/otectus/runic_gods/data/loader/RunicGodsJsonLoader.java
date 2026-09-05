package com.otectus.runic_gods.data.loader;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.otectus.runic_gods.RunicGodsMod;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public abstract class RunicGodsJsonLoader<T> extends SimpleJsonResourceReloadListener {
    /** Matches the {@code key '<name>'} fragment the definition parsers put in their messages. */
    private static final Pattern KEY_IN_MESSAGE = Pattern.compile("key '([^']+)'");

    private final String typeName;

    protected RunicGodsJsonLoader(Gson gson, String folder, String typeName) {
        super(gson, folder);
        this.typeName = typeName;
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> jsonMap, ResourceManager resourceManager, ProfilerFiller profiler) {
        RunicGodsMod.LOGGER.info("[RunicGods] {} reload listener applying — found {} raw JSON entries", typeName, jsonMap.size());

        Map<ResourceLocation, T> parsed = new HashMap<>();
        int errors = 0;

        for (Map.Entry<ResourceLocation, JsonElement> entry : jsonMap.entrySet()) {
            ResourceLocation location = entry.getKey();
            JsonElement element = entry.getValue();

            if (!element.isJsonObject()) {
                RunicGodsMod.LOGGER.warn("Skipping {} {}: not a JSON object", typeName, location);
                errors++;
                continue;
            }
            JsonObject json = element.getAsJsonObject();
            try {
                Optional<T> value = parse(location, json);
                if (value.isPresent()) {
                    parsed.put(location, value.get());
                    RunicGodsMod.LOGGER.info("[RunicGods] Parsed {} '{}'", typeName, location);
                } else {
                    RunicGodsMod.LOGGER.warn("[RunicGods] Parsing {} '{}' returned empty", typeName, location);
                }
            } catch (Exception ex) {
                // One bad file is skipped, never the whole reload
                RunicGodsMod.LOGGER.error("runic_gods data: [ERROR] {} | {} | {}",
                        location, failedKey(ex), ex.getMessage());
                RunicGodsMod.LOGGER.debug("[RunicGods] Parse failure for {} {}", typeName, location, ex);
                errors++;
            }
        }

        onApply(Map.copyOf(parsed));
        RunicGodsMod.LOGGER.info("[RunicGods] Loaded {} {} definitions ({} errors)", parsed.size(), typeName, errors);
    }

    /**
     * Pulls the offending key out of a parse exception message of the form
     * {@code ... key 'weapon_id': ...}, so the log line names a field rather than
     * just the file. Falls back to the definition type when there is no key.
     */
    private String failedKey(Exception ex) {
        String message = ex.getMessage();
        if (message != null) {
            Matcher matcher = KEY_IN_MESSAGE.matcher(message);
            if (matcher.find()) {
                return matcher.group(1);
            }
        }
        return typeName;
    }

    protected abstract Optional<T> parse(ResourceLocation location, JsonObject json);

    protected abstract void onApply(Map<ResourceLocation, T> data);
}
