package com.otectus.runic_gods.compat;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.otectus.runic_gods.data.GodDefinition;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for {@link BiomeGodMapper}. The gods are built from JSON here, and
 * the mapper is driven through its biome-category overload, so no Minecraft
 * bootstrap is needed.
 */
class BiomeGodMapperTest {

    private static final double NO_WILDCARD = 0.0;

    // --- Tests ---

    @Test
    void customGodEntersWildcardPool() {
        List<GodDefinition> candidates = new ArrayList<>(builtIns());
        // Ninth god from a datapack, no spawn_tags at all - defaults to tower:any.
        candidates.add(godWithoutTags("solvane"));

        Set<String> seen = new HashSet<>();
        RandomSource random = seeded(4242);
        for (int i = 0; i < 200; i++) {
            BiomeGodMapper.assign(TowerType.CORE, Set.of(), random, 1.0, candidates)
                    .ifPresent(id -> seen.add(id.getPath()));
        }

        assertEquals(9, seen.size(), "wildcard pool should cover every candidate; saw: " + seen);
        assertTrue(seen.contains("solvane"), "datapack god never rolled; saw: " + seen);
    }

    @Test
    void builtInPoolsMatchLegacyTable() {
        List<GodDefinition> gods = builtIns();

        // Tower-only pools
        assertPool(gods, TowerType.CORE, Set.of(), Set.of("khelr", "mortyss"));
        assertPool(gods, TowerType.NETHER, Set.of(), Set.of("khelr", "mortyss", "umbriel"));
        assertPool(gods, TowerType.END, Set.of(), Set.of("nyxara", "umbriel"));
        assertPool(gods, TowerType.OCEAN, Set.of(), ALL_PATHS);
        assertPool(gods, TowerType.SKY, Set.of(), ALL_PATHS);

        // Land pools, one biome category at a time
        assertPool(gods, TowerType.LAND, Set.of("jungle"), Set.of("viren", "nyxara"));
        assertPool(gods, TowerType.LAND, Set.of("forest"), Set.of("viren", "nyxara"));
        for (String hot : List.of("savanna", "badlands", "sandy", "hot")) {
            assertPool(gods, TowerType.LAND, Set.of(hot), Set.of("chronyx", "khelr", "aurex"));
        }
        for (String cold : List.of("taiga", "snowy", "cold")) {
            assertPool(gods, TowerType.LAND, Set.of(cold), Set.of("mortyss", "viren"));
        }
        for (String wet : List.of("swamp", "mushroom")) {
            assertPool(gods, TowerType.LAND, Set.of(wet), Set.of("umbriel", "nyxara", "mortyss"));
        }
        for (String high : List.of("mountain", "hill")) {
            assertPool(gods, TowerType.LAND, Set.of(high), Set.of("aurex", "khelr", "chronyx"));
        }
        assertPool(gods, TowerType.LAND, Set.of(BiomeGodMapper.CATEGORY_PLAINS),
                Set.of("meridian", "aurex", "khelr"));

        // Relative weights of the legacy weighted tables
        assertRatios(gods, TowerType.CORE, Map.of("khelr", 3.0 / 5, "mortyss", 2.0 / 5));
        assertRatios(gods, TowerType.NETHER,
                Map.of("khelr", 2.0 / 5, "mortyss", 2.0 / 5, "umbriel", 1.0 / 5));
        assertRatios(gods, TowerType.END, Map.of("nyxara", 3.0 / 5, "umbriel", 2.0 / 5));
    }

    @Test
    void exhaustedCandidatesYieldEmpty() {
        RandomSource random = seeded(3);
        Optional<ResourceLocation> result =
                BiomeGodMapper.assign(TowerType.LAND, Set.of("jungle"), random, NO_WILDCARD, List.of());
        assertTrue(result.isEmpty(), "no candidates must produce no assignment");
    }

    // --- Assertions ---

    private static void assertPool(List<GodDefinition> gods, TowerType tower,
                                   Set<String> categories, Set<String> expected) {
        Set<String> seen = new HashSet<>();
        RandomSource random = seeded(99);
        for (int i = 0; i < 2000; i++) {
            BiomeGodMapper.assign(tower, categories, random, NO_WILDCARD, gods)
                    .ifPresent(id -> seen.add(id.getPath()));
        }
        assertEquals(expected, seen, "pool for " + tower + " / " + categories);
    }

    private static void assertRatios(List<GodDefinition> gods, TowerType tower,
                                     Map<String, Double> expected) {
        Map<String, Integer> counts = new HashMap<>();
        RandomSource random = seeded(2024);
        int samples = 2000;
        for (int i = 0; i < samples; i++) {
            BiomeGodMapper.assign(tower, Set.of(), random, NO_WILDCARD, gods)
                    .ifPresent(id -> counts.merge(id.getPath(), 1, Integer::sum));
        }
        for (Map.Entry<String, Double> entry : expected.entrySet()) {
            double observed = counts.getOrDefault(entry.getKey(), 0) / (double) samples;
            double want = entry.getValue();
            assertTrue(Math.abs(observed - want) <= want * 0.15,
                    tower + " share for " + entry.getKey() + " was " + observed + ", expected " + want);
        }
    }

    // --- Test data ---

    private static final Set<String> ALL_PATHS = Set.of(
            "aurex", "chronyx", "khelr", "meridian", "mortyss", "nyxara", "umbriel", "viren");

    /** The eight shipped gods, tagged exactly as their JSON files are. */
    private static List<GodDefinition> builtIns() {
        return List.of(
                god("aurex", "tower:land", "tower:ocean", "tower:sky",
                        "biome:savanna", "biome:badlands", "biome:sandy", "biome:hot",
                        "biome:mountain=2", "biome:hill=2", "biome:plains=2"),
                god("chronyx", "tower:land", "tower:ocean", "tower:sky",
                        "biome:savanna=2", "biome:badlands=2", "biome:sandy=2", "biome:hot=2",
                        "biome:mountain", "biome:hill"),
                god("khelr", "tower:land", "tower:ocean", "tower:sky",
                        "tower:core=3", "tower:nether=2",
                        "biome:savanna=2", "biome:badlands=2", "biome:sandy=2", "biome:hot=2",
                        "biome:mountain=2", "biome:hill=2", "biome:plains"),
                god("meridian", "tower:land", "tower:ocean", "tower:sky", "biome:plains=3"),
                god("mortyss", "tower:land", "tower:ocean", "tower:sky",
                        "tower:core=2", "tower:nether=2",
                        "biome:taiga=3", "biome:snowy=3", "biome:cold=3",
                        "biome:swamp", "biome:mushroom"),
                god("nyxara", "tower:land", "tower:ocean", "tower:sky", "tower:end=3",
                        "biome:jungle", "biome:forest", "biome:swamp=2", "biome:mushroom=2"),
                god("umbriel", "tower:land", "tower:ocean", "tower:sky",
                        "tower:nether=1", "tower:end=2", "biome:swamp=3", "biome:mushroom=3"),
                god("viren", "tower:land", "tower:ocean", "tower:sky",
                        "biome:jungle=3", "biome:forest=3",
                        "biome:taiga", "biome:snowy", "biome:cold")
        );
    }

    private static GodDefinition god(String path, String... spawnTags) {
        StringBuilder tags = new StringBuilder();
        for (String tag : spawnTags) {
            if (tags.length() > 0) tags.append(',');
            tags.append('"').append(tag).append('"');
        }
        return parse(path, "{\"spawn_tags\":[" + tags + "]}");
    }

    private static GodDefinition godWithoutTags(String path) {
        return parse(path, "{}");
    }

    private static GodDefinition parse(String path, String bossJson) {
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath("runic_gods", path);
        JsonObject json = new JsonObject();
        json.addProperty("id", id.toString());
        json.add("boss", JsonParser.parseString(bossJson).getAsJsonObject());
        return GodDefinition.fromJson(id, json).orElseThrow();
    }

    private static RandomSource seeded(long seed) {
        return RandomSource.create(seed);
    }
}
