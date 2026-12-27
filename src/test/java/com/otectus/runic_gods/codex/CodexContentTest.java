package com.otectus.runic_gods.codex;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.otectus.runic_gods.TestBootstrap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The shipped Divine Codex is whole: every file parses, every chapter has
 * something in it, every text it names is translated, every icon is an item
 * that exists and every recipe it draws is one the mod ships. The questions
 * the brief requires the troubleshooting chapter to answer are all there.
 */
class CodexContentTest {

    private static final Path CODEX = Path.of("src/main/resources/assets/runic_gods/codex");
    private static final Path LANG = Path.of("src/main/resources/assets/runic_gods/lang/en_us.json");
    private static final Path RECIPES = Path.of("src/main/resources/data/runic_gods/recipe");
    private static final Path MOD_ITEMS = Path.of("src/main/java/com/otectus/runic_gods/registry/ModItems.java");
    private static final Pattern REGISTERED = Pattern.compile("ITEMS\\.register\\(\"([a-z0-9_]+)\"");

    @BeforeAll
    static void bootstrap() {
        TestBootstrap.ensure();
    }

    static Map<ResourceLocation, JsonElement> files() throws IOException {
        Map<ResourceLocation, JsonElement> files = new HashMap<>();
        try (Stream<Path> paths = Files.walk(CODEX)) {
            for (Path path : paths.filter(p -> p.toString().endsWith(".json")).toList()) {
                String relative = CODEX.relativize(path).toString().replace('\\', '/');
                files.put(ResourceLocation.fromNamespaceAndPath("runic_gods", relative.substring(0, relative.length() - 5)),
                        JsonParser.parseString(Files.readString(path, StandardCharsets.UTF_8)));
            }
        }
        return files;
    }

    static CodexDefinition.Book book() throws IOException {
        return CodexDefinition.Book.assemble(files());
    }

    @Test
    void theShippedBookAssemblesWithoutProblems() throws IOException {
        CodexDefinition.Book book = book();
        assertTrue(book.problems().isEmpty(), "codex problems:\n" + String.join("\n", book.problems()));
        assertEquals(13, book.chapters().size(), "chapter count");
        for (CodexDefinition.Chapter chapter : book.chapters()) {
            assertTrue(!book.entriesOf(chapter.id()).isEmpty() || chapter.generated() != null,
                    chapter.id() + " has nothing in it");
        }
        int entries = book.entries().values().stream().mapToInt(List::size).sum();
        assertTrue(entries >= 50, "a full guide has at least fifty entries, found " + entries);
    }

    @Test
    void everyTextTheBookNamesIsTranslated() throws IOException {
        JsonObject lang = JsonParser.parseString(Files.readString(LANG, StandardCharsets.UTF_8)).getAsJsonObject();
        CodexDefinition.Book book = book();
        List<String> missing = new ArrayList<>();
        for (CodexDefinition.Chapter chapter : book.chapters()) {
            require(lang, chapter.titleKey(), missing);
            require(lang, chapter.descriptionKey(), missing);
        }
        for (List<CodexDefinition.Entry> entries : book.entries().values()) {
            for (CodexDefinition.Entry entry : entries) {
                require(lang, entry.titleKey(), missing);
                for (CodexDefinition.Page page : entry.pages()) {
                    if (page.title() != null) require(lang, page.title(), missing);
                    if (page instanceof CodexDefinition.Text text) require(lang, text.text(), missing);
                    if (page instanceof CodexDefinition.Spotlight spotlight && spotlight.text() != null) {
                        require(lang, spotlight.text(), missing);
                    }
                    if (page instanceof CodexDefinition.Crafting crafting && crafting.text() != null) {
                        require(lang, crafting.text(), missing);
                    }
                }
            }
        }
        assertTrue(missing.isEmpty(), "untranslated codex keys: " + missing);
    }

    @Test
    void everyIconAndSpotlightIsARealItem() throws IOException {
        Set<String> modItems = new HashSet<>();
        Matcher matcher = REGISTERED.matcher(Files.readString(MOD_ITEMS, StandardCharsets.UTF_8));
        while (matcher.find()) modItems.add(matcher.group(1));
        CodexDefinition.Book book = book();
        List<String> unknown = new ArrayList<>();
        for (CodexDefinition.Chapter chapter : book.chapters()) {
            check(chapter.icon(), modItems, chapter.id() + " icon", unknown);
        }
        for (List<CodexDefinition.Entry> entries : book.entries().values()) {
            for (CodexDefinition.Entry entry : entries) {
                check(entry.icon(), modItems, entry.id() + " icon", unknown);
                for (CodexDefinition.Page page : entry.pages()) {
                    if (page instanceof CodexDefinition.Spotlight spotlight) {
                        for (ResourceLocation item : spotlight.items()) check(item, modItems, entry.id() + " spotlight", unknown);
                    }
                }
            }
        }
        assertTrue(unknown.isEmpty(), "unknown items: " + unknown);
    }

    @Test
    void everyRecipeTheBookDrawsShipsWithTheMod() throws IOException {
        List<String> unknown = new ArrayList<>();
        for (List<CodexDefinition.Entry> entries : book().entries().values()) {
            for (CodexDefinition.Entry entry : entries) {
                for (CodexDefinition.Page page : entry.pages()) {
                    if (page instanceof CodexDefinition.Crafting crafting) {
                        for (ResourceLocation recipe : crafting.recipes()) {
                            if (!recipe.getNamespace().equals("runic_gods")
                                    || !Files.isRegularFile(RECIPES.resolve(recipe.getPath() + ".json"))) {
                                unknown.add(entry.id() + " -> " + recipe);
                            }
                        }
                    }
                }
            }
        }
        assertTrue(unknown.isEmpty(), "recipes the mod does not ship: " + unknown);
    }

    @Test
    void troubleshootingAnswersTheQuestionsTheBriefRequires() throws IOException {
        CodexDefinition.Book book = book();
        for (String question : List.of("ts_rune", "ts_offering", "ts_blessings", "ts_locator", "ts_rematch", "ts_recover")) {
            CodexDefinition.Entry entry = book.entry(ResourceLocation.fromNamespaceAndPath("runic_gods", question));
            assertNotNull(entry, "missing troubleshooting entry " + question);
            assertEquals(ResourceLocation.fromNamespaceAndPath("runic_gods", "troubleshooting"), entry.chapter());
        }
        assertNotNull(book.entry(ResourceLocation.fromNamespaceAndPath("runic_gods", "world_rules")), "the world rules page is missing");
        CodexDefinition.Chapter pantheon = book.chapter(ResourceLocation.fromNamespaceAndPath("runic_gods", "pantheon"));
        assertNotNull(pantheon);
        assertEquals("patrons", pantheon.generated(), "the pantheon lists the server's gods");
    }

    // --- The parser refuses what the screen could not draw ------------------------------------

    @Test
    void theParserRejectsMalformedEntries() {
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath("runic_gods", "bad");
        assertThrows(IllegalArgumentException.class, () -> CodexDefinition.entry(id, json(
                "{\"chapter\":\"start\",\"icon\":\"book\",\"pages\":[{\"type\":\"text\",\"text\":\"k\"}],\"colour\":1}")),
                "an unknown key");
        assertThrows(IllegalArgumentException.class, () -> CodexDefinition.entry(id, json(
                "{\"chapter\":\"start\",\"icon\":\"book\",\"pages\":[{\"type\":\"video\",\"text\":\"k\"}]}")),
                "an unknown page type");
        assertThrows(IllegalArgumentException.class, () -> CodexDefinition.entry(id, json(
                "{\"chapter\":\"start\",\"icon\":\"book\",\"pages\":[{\"type\":\"text\"}]}")), "a text page with no text");
        assertThrows(IllegalArgumentException.class, () -> CodexDefinition.entry(id, json(
                "{\"chapter\":\"start\",\"icon\":\"book\",\"pages\":[{\"type\":\"spotlight\",\"item\":\"a\",\"items\":[\"b\"]}]}")),
                "both item and items");
        assertThrows(IllegalArgumentException.class, () -> CodexDefinition.entry(id, json(
                "{\"chapter\":\"start\",\"icon\":\"book\",\"pages\":[{\"type\":\"generated\",\"source\":\"secrets\"}]}")),
                "an unknown generated source");
        assertThrows(IllegalArgumentException.class, () -> CodexDefinition.entry(id, json(
                "{\"chapter\":\"start\",\"icon\":\"book\",\"pages\":[]}")), "no pages");
        assertThrows(IllegalArgumentException.class, () -> CodexDefinition.chapter(id, json(
                "{\"icon\":\"book\",\"schema\":2}")), "a future schema");
    }

    @Test
    void aBrokenFileIsLeftOutAndNamed() {
        Map<ResourceLocation, JsonElement> files = new HashMap<>();
        files.put(ResourceLocation.fromNamespaceAndPath("pack", "chapters/extra"), json("{\"icon\":\"book\",\"sort\":5}"));
        files.put(ResourceLocation.fromNamespaceAndPath("pack", "entries/good"), json(
                "{\"chapter\":\"extra\",\"icon\":\"book\",\"pages\":[{\"type\":\"text\",\"text\":\"pack.k\"}]}"));
        files.put(ResourceLocation.fromNamespaceAndPath("pack", "entries/orphan"), json(
                "{\"chapter\":\"nowhere\",\"icon\":\"book\",\"pages\":[{\"type\":\"text\",\"text\":\"pack.k\"}]}"));
        files.put(ResourceLocation.fromNamespaceAndPath("pack", "entries/broken"), json("{\"chapter\":\"extra\"}"));
        CodexDefinition.Book book = CodexDefinition.Book.assemble(files);
        assertEquals(1, book.entriesOf(ResourceLocation.fromNamespaceAndPath("pack", "extra")).size(), "the good entry stays");
        assertEquals(2, book.problems().size(), "the orphan and the broken file are named: " + book.problems());
        assertFalse(book.problems().stream().anyMatch(problem -> problem.contains("good")));
    }

    // --- Helpers -------------------------------------------------------------------------------

    private static JsonObject json(String raw) {
        return JsonParser.parseString(raw).getAsJsonObject();
    }

    private static void require(JsonObject lang, String key, List<String> missing) {
        if (!lang.has(key)) missing.add(key);
    }

    private static void check(ResourceLocation item, Set<String> modItems, String where, List<String> unknown) {
        boolean known = item.getNamespace().equals("runic_gods") ? modItems.contains(item.getPath())
                : BuiltInRegistries.ITEM.containsKey(item);
        if (!known) unknown.add(where + ": " + item);
    }
}
