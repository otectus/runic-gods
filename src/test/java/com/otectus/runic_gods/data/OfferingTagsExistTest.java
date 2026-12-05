package com.otectus.runic_gods.data;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Phase 2a taught the item rule validators to read accept_tags and deny_tags,
 * which turned ten of them into rules naming tags that were never authored. A
 * validator whose accept tag does not exist rejects every stack in the game, so
 * a missing or empty tag file is a shipped dead end, not a cosmetic gap.
 */
class OfferingTagsExistTest {

    private static final Path VALIDATORS =
            Path.of("src/main/resources/data/runic_gods/runic_gods/offering_validators");
    private static final Path ITEM_TAGS =
            Path.of("src/main/resources/data/runic_gods/tags/items");

    @Test
    void everyTagNamedByABuiltInValidatorExistsAndIsNonEmpty() {
        Set<String> named = tagsNamedByValidators();
        assertFalse(named.isEmpty(), "no tags collected from " + VALIDATORS.toAbsolutePath());

        List<String> problems = new ArrayList<>();
        for (String tag : named) {
            Path file = ITEM_TAGS.resolve(tag + ".json");
            if (!Files.isRegularFile(file)) {
                problems.add("missing tag file " + file);
                continue;
            }
            JsonArray values = readJson(file).getAsJsonArray("values");
            if (values == null || values.isEmpty()) {
                problems.add("empty tag file " + file);
            }
        }

        assertTrue(problems.isEmpty(), "offering tags are unusable: " + problems);
    }

    /** Every {@code runic_gods:} item tag any built-in validator accepts or denies. */
    private static Set<String> tagsNamedByValidators() {
        Assumptions.assumeTrue(Files.isDirectory(VALIDATORS),
                "validators not found at " + VALIDATORS.toAbsolutePath());

        Set<String> tags = new LinkedHashSet<>();
        try (Stream<Path> files = Files.list(VALIDATORS)) {
            for (Path file : files.filter(p -> p.toString().endsWith(".json")).toList()) {
                JsonObject rules = readJson(file).getAsJsonObject("rules");
                if (rules == null) continue;
                for (String key : List.of("accept_tags", "deny_tags")) {
                    if (!rules.has(key)) continue;
                    for (JsonElement element : rules.getAsJsonArray(key)) {
                        String raw = element.getAsString();
                        if (raw.startsWith("#")) {
                            raw = raw.substring(1);
                        }
                        if (raw.startsWith("runic_gods:")) {
                            tags.add(raw.substring("runic_gods:".length()));
                        }
                    }
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return tags;
    }

    private static JsonObject readJson(Path file) {
        try {
            return JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
