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
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Guards the god-defeat advancement tree and the sigil recipes it unlocks:
 * a renamed god, a dangling parent, or a missing lang key fails in CI rather
 * than as a silently unloadable advancement in someone's world.
 */
class AdvancementDataTest {

    private static final Path ADVANCEMENTS =
            Path.of("src/main/resources/data/runic_gods/advancement");
    private static final Path RECIPES =
            Path.of("src/main/resources/data/runic_gods/recipe");
    private static final Path LANG =
            Path.of("src/main/resources/assets/runic_gods/lang/en_us.json");
    private static final Path MOD_ITEMS =
            Path.of("src/main/java/com/otectus/runic_gods/registry/ModItems.java");

    private static final Pattern REGISTERED_ITEM = Pattern.compile("ITEMS\\.register\\(\"([^\"]+)\"");

    private static final String TRIGGER = "runic_gods:god_defeated";

    private static final Set<String> GOD_IDS = Set.of(
            "runic_gods:aurex", "runic_gods:nyxara", "runic_gods:khelr", "runic_gods:viren",
            "runic_gods:mortyss", "runic_gods:chronyx", "runic_gods:meridian", "runic_gods:umbriel"
    );

    @Test
    void everyParentResolvesToAnExistingAdvancement() {
        Map<String, JsonObject> advancements = loadAdvancements();
        for (var entry : advancements.entrySet()) {
            JsonObject json = entry.getValue();
            if (!json.has("parent")) continue;
            String parent = json.get("parent").getAsString();
            assertTrue(advancements.containsKey(parent),
                    entry.getKey() + " names missing parent " + parent);
        }
    }

    @Test
    void everyGodConditionNamesARealGod() {
        for (var entry : loadAdvancements().entrySet()) {
            for (JsonObject criterion : criteria(entry.getValue())) {
                if (!TRIGGER.equals(criterion.get("trigger").getAsString())) continue;
                JsonObject conditions = criterion.getAsJsonObject("conditions");
                if (conditions == null || !conditions.has("god")) continue;
                String god = conditions.get("god").getAsString();
                assertTrue(GOD_IDS.contains(god),
                        entry.getKey() + " names unknown god " + god);
            }
        }
    }

    @Test
    void pantheonRequiresAllEightGodsSeparately() {
        JsonObject pantheon = loadAdvancements().get("runic_gods:pantheon");
        assertNotNull(pantheon, "pantheon.json is missing");
        assertEquals(8, pantheon.getAsJsonObject("criteria").size(),
                "pantheon should have one criterion per god");
        JsonArray requirements = pantheon.getAsJsonArray("requirements");
        assertNotNull(requirements, "pantheon must list requirements so all gods are required");
        assertEquals(8, requirements.size(),
                "pantheon should list eight requirement groups, not an any-of group");
    }

    @Test
    void everyDisplayedAdvancementHasItsLangKeys() {
        JsonObject lang = readJson(LANG);
        for (var entry : loadAdvancements().entrySet()) {
            JsonObject display = entry.getValue().getAsJsonObject("display");
            if (display == null) continue;
            for (String field : List.of("title", "description")) {
                String key = display.getAsJsonObject(field).get("translate").getAsString();
                assertTrue(lang.has(key), entry.getKey() + " uses missing lang key " + key);
            }
        }
    }

    @Test
    void everyRewardedRecipeExists() {
        for (var entry : loadAdvancements().entrySet()) {
            JsonObject rewards = entry.getValue().getAsJsonObject("rewards");
            if (rewards == null || !rewards.has("recipes")) continue;
            for (JsonElement element : rewards.getAsJsonArray("recipes")) {
                String id = element.getAsString();
                assertTrue(id.startsWith("runic_gods:"), entry.getKey() + " rewards foreign recipe " + id);
                Path file = RECIPES.resolve(id.substring("runic_gods:".length()) + ".json");
                assertTrue(Files.isRegularFile(file),
                        entry.getKey() + " rewards missing recipe file " + file);
            }
        }
    }

    @Test
    void everySigilRecipeBindsItsGodAndUsesRealItems() {
        Assumptions.assumeTrue(Files.isDirectory(RECIPES),
                "recipes not found at " + RECIPES.toAbsolutePath());
        Set<String> items = registeredItems();

        for (String god : GOD_IDS) {
            String path = god.substring("runic_gods:".length());
            Path file = RECIPES.resolve("deity_sigil_" + path + ".json");
            assertTrue(Files.isRegularFile(file), "missing sigil recipe " + file);
            JsonObject json = readJson(file);

            JsonObject result = json.getAsJsonObject("result");
            assertEquals("runic_gods:deity_sigil", result.get("id").getAsString(),
                    file + " does not produce a deity sigil");
            JsonObject components = result.getAsJsonObject("components");
            assertNotNull(components, file + " is missing result components");
            assertEquals(god, components.get("runic_gods:god_id").getAsString(),
                    file + " components " + components + " does not bind " + god);

            List<String> ingredients = new ArrayList<>();
            JsonObject key = json.getAsJsonObject("key");
            for (String symbol : key.keySet()) {
                ingredients.add(key.getAsJsonObject(symbol).get("item").getAsString());
            }
            assertTrue(ingredients.contains("runic_gods:runic_fragment"),
                    file + " does not cost runic fragments");
            for (String ingredient : ingredients) {
                assertTrue(items.contains(ingredient),
                        file + " uses unregistered item " + ingredient);
            }
        }
    }

    // --- Fixtures ---

    /** Every advancement file keyed by its {@code runic_gods:<path>} id. */
    private static Map<String, JsonObject> loadAdvancements() {
        Assumptions.assumeTrue(Files.isDirectory(ADVANCEMENTS),
                "advancements not found at " + ADVANCEMENTS.toAbsolutePath());

        Map<String, JsonObject> loaded = new LinkedHashMap<>();
        try (Stream<Path> files = Files.walk(ADVANCEMENTS)) {
            for (Path file : files.filter(p -> p.toString().endsWith(".json")).toList()) {
                String id = ADVANCEMENTS.relativize(file).toString()
                        .replace('\\', '/').replace(".json", "");
                loaded.put("runic_gods:" + id, readJson(file));
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        assertFalse(loaded.isEmpty(), "no advancements found in " + ADVANCEMENTS);
        return loaded;
    }

    private static List<JsonObject> criteria(JsonObject advancement) {
        List<JsonObject> list = new ArrayList<>();
        JsonObject criteria = advancement.getAsJsonObject("criteria");
        for (String name : criteria.keySet()) {
            list.add(criteria.getAsJsonObject(name));
        }
        return list;
    }

    /** Item ids the mod registers, as {@code runic_gods:<path>} strings. */
    private static Set<String> registeredItems() {
        Assumptions.assumeTrue(Files.isRegularFile(MOD_ITEMS),
                "item registry not found at " + MOD_ITEMS.toAbsolutePath());
        Set<String> ids = new HashSet<>();
        try {
            Matcher matcher = REGISTERED_ITEM.matcher(Files.readString(MOD_ITEMS, StandardCharsets.UTF_8));
            while (matcher.find()) {
                ids.add("runic_gods:" + matcher.group(1));
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        assertFalse(ids.isEmpty(), "no registered items found in " + MOD_ITEMS);
        return ids;
    }

    private static JsonObject readJson(Path file) {
        try {
            return JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8))
                    .getAsJsonObject();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
