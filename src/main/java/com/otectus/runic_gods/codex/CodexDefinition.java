package com.otectus.runic_gods.codex;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.otectus.runic_gods.util.RunicIds;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The Divine Codex's structure, as resource packs declare it under
 * {@code assets/<namespace>/codex/}: one file per chapter in {@code chapters/},
 * one per entry in {@code entries/}. Text lives in the language files and
 * every number the codex shows comes from the server, so these files only say
 * what goes where.
 *
 * Parsing is side-neutral and strict - an unknown key, a page type the screen
 * cannot draw or a missing text is an error naming its file - so the rules run
 * in unit tests and a pack author sees their mistake instead of a blank page.
 */
public final class CodexDefinition {

    public static final int SCHEMA = 1;
    public static final int MAX_PAGES = 32;
    public static final int MAX_ITEMS = 16;
    public static final int MAX_SEE_ALSO = 8;
    public static final int MAX_CHAPTERS = 64;
    public static final int MAX_ENTRIES = 512;

    private static final Set<String> CHAPTER_KEYS = Set.of("schema", "sort", "icon", "generated", "comment");
    private static final Set<String> ENTRY_KEYS = Set.of("schema", "chapter", "sort", "icon", "pages", "see_also", "comment");
    private static final Set<String> PAGE_KEYS = Set.of("type", "title", "text", "item", "items", "recipe", "recipes",
            "source", "comment");
    /** What a chapter may append to itself: one entry per god the server knows. */
    public static final Set<String> CHAPTER_SOURCES = Set.of("patrons");
    /** What a generated page may show; patron pages are added by the patrons source. */
    public static final Set<String> PAGE_SOURCES = Set.of("world");

    private CodexDefinition() {
    }

    /** One chapter: its place in the contents and its icon. */
    public record Chapter(ResourceLocation id, int sort, ResourceLocation icon, @Nullable String generated) {
        public String titleKey() {
            return id.getNamespace() + ".codex.chapter." + id.getPath();
        }

        public String descriptionKey() {
            return titleKey() + ".desc";
        }
    }

    /** One entry: a titled run of pages within a chapter. */
    public record Entry(ResourceLocation id, ResourceLocation chapter, int sort, ResourceLocation icon,
                        List<Page> pages, List<ResourceLocation> seeAlso) {
        public Entry {
            pages = List.copyOf(pages);
            seeAlso = List.copyOf(seeAlso);
        }

        public String titleKey() {
            return id.getNamespace() + ".codex.entry." + id.getPath();
        }
    }

    /** What a page shows. Every text is a translation key. */
    public sealed interface Page permits Text, Spotlight, Crafting, Generated {
        @Nullable
        String title();
    }

    /** Prose, flowing across as many pages as it needs. */
    public record Text(@Nullable String title, String text) implements Page {
    }

    /** One item (or several, in turn) shown large, with an optional caption. */
    public record Spotlight(List<ResourceLocation> items, @Nullable String title, @Nullable String text) implements Page {
        public Spotlight {
            items = List.copyOf(items);
        }
    }

    /** A crafting recipe (or several, in turn) drawn as a grid, from the recipes the server sent. */
    public record Crafting(List<ResourceLocation> recipes, @Nullable String title, @Nullable String text) implements Page {
        public Crafting {
            recipes = List.copyOf(recipes);
        }
    }

    /** A page the server writes from its own definitions and configuration. */
    public record Generated(String source, @Nullable String title) implements Page {
    }

    /** Every chapter in order, each with its entries in order, and what could not be used. */
    public record Book(List<Chapter> chapters, Map<ResourceLocation, List<Entry>> entries, List<String> problems) {
        public static final Book EMPTY = new Book(List.of(), Map.of(), List.of());

        public Book {
            chapters = List.copyOf(chapters);
            Map<ResourceLocation, List<Entry>> copy = new LinkedHashMap<>();
            entries.forEach((chapter, list) -> copy.put(chapter, List.copyOf(list)));
            entries = java.util.Collections.unmodifiableMap(copy);
            problems = List.copyOf(problems);
        }

        public List<Entry> entriesOf(ResourceLocation chapter) {
            return entries.getOrDefault(chapter, List.of());
        }

        @Nullable
        public Entry entry(ResourceLocation id) {
            for (List<Entry> list : entries.values()) {
                for (Entry entry : list) {
                    if (entry.id().equals(id)) return entry;
                }
            }
            return null;
        }

        @Nullable
        public Chapter chapter(ResourceLocation id) {
            for (Chapter chapter : chapters) {
                if (chapter.id().equals(id)) return chapter;
            }
            return null;
        }

        /**
         * Assembles a book from raw files keyed {@code <namespace>:chapters/<id>}
         * and {@code <namespace>:entries/<id>}. A broken file is left out and named in
         * {@link #problems()}; the rest of the book still works.
         */
        public static Book assemble(Map<ResourceLocation, JsonElement> files) {
            List<String> problems = new ArrayList<>();
            List<Chapter> chapters = new ArrayList<>();
            List<Entry> entries = new ArrayList<>();
            files.entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(file -> {
                ResourceLocation key = file.getKey();
                String path = key.getPath();
                int slash = path.indexOf('/');
                String folder = slash < 0 ? "" : path.substring(0, slash);
                ResourceLocation id = slash < 0 ? null : ResourceLocation.tryBuild(key.getNamespace(), path.substring(slash + 1));
                try {
                    if (id == null || !(folder.equals("chapters") || folder.equals("entries"))) {
                        throw new IllegalArgumentException("codex files belong in codex/chapters/ or codex/entries/");
                    }
                    if (!file.getValue().isJsonObject()) {
                        throw new IllegalArgumentException("must be a JSON object");
                    }
                    if (folder.equals("chapters")) {
                        if (chapters.size() >= MAX_CHAPTERS) throw new IllegalArgumentException("at most " + MAX_CHAPTERS + " chapters");
                        chapters.add(CodexDefinition.chapter(id, file.getValue().getAsJsonObject()));
                    } else {
                        if (entries.size() >= MAX_ENTRIES) throw new IllegalArgumentException("at most " + MAX_ENTRIES + " entries");
                        entries.add(CodexDefinition.entry(id, file.getValue().getAsJsonObject()));
                    }
                } catch (RuntimeException e) {
                    problems.add(key + ": " + e.getMessage());
                }
            });
            chapters.sort(Comparator.comparingInt(Chapter::sort).thenComparing(Chapter::id));
            Map<ResourceLocation, List<Entry>> byChapter = new LinkedHashMap<>();
            for (Chapter chapter : chapters) {
                byChapter.put(chapter.id(), new ArrayList<>());
            }
            for (Entry entry : entries) {
                List<Entry> list = byChapter.get(entry.chapter());
                if (list == null) {
                    problems.add(entry.id() + ": names unknown chapter " + entry.chapter());
                    continue;
                }
                list.add(entry);
            }
            byChapter.values().forEach(list -> list.sort(Comparator.comparingInt(Entry::sort).thenComparing(Entry::id)));
            for (Entry entry : entries) {
                for (ResourceLocation target : entry.seeAlso()) {
                    boolean known = entries.stream().anyMatch(other -> other.id().equals(target));
                    if (!known) problems.add(entry.id() + ": see_also names unknown entry " + target);
                }
            }
            return new Book(chapters, byChapter, problems);
        }
    }

    // --- Parsing -------------------------------------------------------------------------------

    public static Chapter chapter(ResourceLocation id, JsonObject json) {
        rejectUnknown(json, CHAPTER_KEYS, "chapter");
        schema(json);
        String generated = optionalString(json, "generated");
        if (generated != null && !CHAPTER_SOURCES.contains(generated)) {
            throw new IllegalArgumentException("unknown generated source '" + generated + "', known: " + CHAPTER_SOURCES);
        }
        return new Chapter(id, sort(json), requiredId(json, "icon", "minecraft"), generated);
    }

    public static Entry entry(ResourceLocation id, JsonObject json) {
        rejectUnknown(json, ENTRY_KEYS, "entry");
        schema(json);
        ResourceLocation chapter = requiredId(json, "chapter", id.getNamespace());
        JsonElement pagesElement = json.get("pages");
        if (pagesElement == null || !pagesElement.isJsonArray() || pagesElement.getAsJsonArray().isEmpty()) {
            throw new IllegalArgumentException("pages must be a non-empty array");
        }
        JsonArray pagesArray = pagesElement.getAsJsonArray();
        if (pagesArray.size() > MAX_PAGES) {
            throw new IllegalArgumentException("at most " + MAX_PAGES + " pages");
        }
        List<Page> pages = new ArrayList<>();
        for (int i = 0; i < pagesArray.size(); i++) {
            JsonElement element = pagesArray.get(i);
            if (!element.isJsonObject()) {
                throw new IllegalArgumentException("pages[" + i + "] must be an object");
            }
            try {
                pages.add(page(element.getAsJsonObject()));
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException("pages[" + i + "]: " + e.getMessage());
            }
        }
        List<ResourceLocation> seeAlso = idList(json, "see_also", id.getNamespace(), MAX_SEE_ALSO);
        return new Entry(id, chapter, sort(json), requiredId(json, "icon", "minecraft"), pages, seeAlso);
    }

    static Page page(JsonObject json) {
        rejectUnknown(json, PAGE_KEYS, "page");
        String type = optionalString(json, "type");
        if (type == null) {
            throw new IllegalArgumentException("type is required");
        }
        String title = optionalString(json, "title");
        String text = optionalString(json, "text");
        return switch (type) {
            case "text" -> {
                if (text == null) throw new IllegalArgumentException("a text page needs text");
                yield new Text(title, text);
            }
            case "spotlight" -> new Spotlight(oneOrMany(json, "item", "items", "minecraft"), title, text);
            case "crafting" -> new Crafting(oneOrMany(json, "recipe", "recipes", "minecraft"), title, text);
            case "generated" -> {
                String source = optionalString(json, "source");
                if (source == null || !PAGE_SOURCES.contains(source)) {
                    throw new IllegalArgumentException("unknown generated source '" + source + "', known: " + PAGE_SOURCES);
                }
                yield new Generated(source, title);
            }
            default -> throw new IllegalArgumentException("unknown page type '" + type
                    + "', known: text, spotlight, crafting, generated");
        };
    }

    // --- Helpers -------------------------------------------------------------------------------

    private static void rejectUnknown(JsonObject json, Set<String> allowed, String what) {
        for (String key : json.keySet()) {
            if (!allowed.contains(key)) {
                throw new IllegalArgumentException("unknown " + what + " key '" + key + "'");
            }
        }
    }

    private static void schema(JsonObject json) {
        if (json.has("schema") && (!json.get("schema").isJsonPrimitive() || json.get("schema").getAsInt() != SCHEMA)) {
            throw new IllegalArgumentException("schema must be " + SCHEMA);
        }
    }

    private static int sort(JsonObject json) {
        if (!json.has("sort")) return 1000;
        JsonElement value = json.get("sort");
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) {
            throw new IllegalArgumentException("sort must be a number");
        }
        return value.getAsInt();
    }

    @Nullable
    private static String optionalString(JsonObject json, String key) {
        if (!json.has(key)) return null;
        JsonElement value = json.get(key);
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString() || value.getAsString().isBlank()) {
            throw new IllegalArgumentException(key + " must be a non-empty string");
        }
        return value.getAsString();
    }

    private static ResourceLocation requiredId(JsonObject json, String key, String defaultNamespace) {
        String raw = optionalString(json, key);
        if (raw == null) {
            throw new IllegalArgumentException(key + " is required");
        }
        return RunicIds.tryResolve(raw, defaultNamespace)
                .orElseThrow(() -> new IllegalArgumentException(key + " is not a valid id: " + raw));
    }

    private static List<ResourceLocation> oneOrMany(JsonObject json, String one, String many, String defaultNamespace) {
        if (json.has(one) == json.has(many)) {
            throw new IllegalArgumentException("give exactly one of '" + one + "' or '" + many + "'");
        }
        if (json.has(one)) {
            return List.of(requiredId(json, one, defaultNamespace));
        }
        List<ResourceLocation> ids = idList(json, many, defaultNamespace, MAX_ITEMS);
        if (ids.isEmpty()) {
            throw new IllegalArgumentException(many + " must not be empty");
        }
        return ids;
    }

    private static List<ResourceLocation> idList(JsonObject json, String key, String defaultNamespace, int max) {
        if (!json.has(key)) return List.of();
        JsonElement value = json.get(key);
        if (!value.isJsonArray()) {
            throw new IllegalArgumentException(key + " must be an array");
        }
        JsonArray array = value.getAsJsonArray();
        if (array.size() > max) {
            throw new IllegalArgumentException(key + " holds at most " + max + " ids");
        }
        List<ResourceLocation> ids = new ArrayList<>();
        for (JsonElement element : array) {
            if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString()) {
                throw new IllegalArgumentException(key + " must hold strings");
            }
            String raw = element.getAsString();
            ids.add(RunicIds.tryResolve(raw, defaultNamespace)
                    .orElseThrow(() -> new IllegalArgumentException(key + " holds an invalid id: " + raw)));
        }
        return ids;
    }
}
