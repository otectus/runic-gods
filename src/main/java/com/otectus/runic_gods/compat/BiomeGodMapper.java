package com.otectus.runic_gods.compat;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.data.GodDefinition;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.biome.Biome;
import net.neoforged.neoforge.common.Tags;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Assigns a god to a BrassAmber Battletower based on tower type, biome, and a
 * configurable "wildcard" roll that bypasses the mapping.
 *
 * The pools are data-driven: each god's {@code boss.spawn_tags} list carries
 * {@code tower:<type>} and {@code biome:<category>} entries with optional
 * {@code =weight} suffixes, so a datapack god joins the pools without any code
 * change. The candidate list is supplied by the caller, which lets it exclude
 * gods that already own a tower.
 *
 * Pure logic — no side effects, no Minecraft I/O — so it's unit-testable via
 * the {@code Set<String>} category overload.
 */
public final class BiomeGodMapper {
    private BiomeGodMapper() {}

    /** Category used when no other biome category applies (plains and friends). */
    public static final String CATEGORY_PLAINS = "plains";

    private static final String TOWER_PREFIX = "tower:";
    private static final String BIOME_PREFIX = "biome:";
    private static final String TOWER_ANY = "tower:any";

    private record WeightedGod(ResourceLocation godId, int weight) {}

    /**
     * Roll a god for the given tower / biome.
     * @param tower the BABT tower type (never null)
     * @param biome the biome at the tower top (may be null; treated as plains)
     * @param random the RNG to use
     * @param wildcardChance probability [0,1] of bypassing the mapping and rolling uniformly
     * @param candidates the gods still eligible for an assignment
     */
    public static Optional<ResourceLocation> assign(TowerType tower, Holder<Biome> biome,
                                                    RandomSource random, double wildcardChance,
                                                    Collection<GodDefinition> candidates) {
        return assign(tower, biomeCategories(biome), random, wildcardChance, candidates);
    }

    /**
     * Category-set overload — the form the pool logic actually uses, and the one
     * unit tests drive without a Minecraft bootstrap.
     */
    public static Optional<ResourceLocation> assign(TowerType tower, Set<String> biomeCategories,
                                                    RandomSource random, double wildcardChance,
                                                    Collection<GodDefinition> candidates) {
        if (tower == null) return Optional.empty();
        if (candidates == null || candidates.isEmpty()) return Optional.empty();

        List<GodDefinition> all = List.copyOf(candidates);

        if (wildcardChance > 0 && random.nextDouble() < wildcardChance) {
            return Optional.of(uniform(all, random));
        }

        List<WeightedGod> pool = poolFor(tower, biomeCategories, all);
        if (pool.isEmpty()) {
            // Safety net: uniform over every candidate
            return Optional.of(uniform(all, random));
        }
        return Optional.of(rollWeighted(pool, random));
    }

    // --- Pools ---

    static List<WeightedGod> poolFor(TowerType tower, Set<String> biomeCategories,
                                     List<GodDefinition> candidates) {
        if (tower == TowerType.LAND) {
            List<WeightedGod> byBiome = new ArrayList<>();
            for (GodDefinition god : candidates) {
                int weight = biomeWeight(god, biomeCategories);
                if (weight > 0) byBiome.add(new WeightedGod(god.id(), weight));
            }
            if (!byBiome.isEmpty()) return byBiome;
        }

        String towerKey = TOWER_PREFIX + tower.name().toLowerCase(java.util.Locale.ROOT);
        List<WeightedGod> pool = new ArrayList<>();
        for (GodDefinition god : candidates) {
            Map<String, Integer> tags = god.boss().spawnTagWeights();
            int weight = tags.getOrDefault(towerKey, 0) + tags.getOrDefault(TOWER_ANY, 0);
            if (weight > 0) pool.add(new WeightedGod(god.id(), weight));
        }
        return pool;
    }

    private static int biomeWeight(GodDefinition god, Set<String> biomeCategories) {
        if (biomeCategories == null || biomeCategories.isEmpty()) return 0;
        Map<String, Integer> tags = god.boss().spawnTagWeights();
        int weight = 0;
        for (String category : biomeCategories) {
            weight += tags.getOrDefault(BIOME_PREFIX + category, 0);
        }
        return weight;
    }

    // --- Biome classification ---

    /**
     * Every category that applies to this biome, using the same tag checks the
     * hard-coded land pool used before the tags existed. Never empty: a biome
     * that matches nothing is {@link #CATEGORY_PLAINS}.
     */
    public static Set<String> biomeCategories(Holder<Biome> biome) {
        Set<String> categories = new LinkedHashSet<>();
        if (biome == null) return Set.of(CATEGORY_PLAINS);

        if (isIn(biome, BiomeTags.IS_JUNGLE)) categories.add("jungle");
        if (isIn(biome, BiomeTags.IS_FOREST)) categories.add("forest");
        if (isIn(biome, BiomeTags.IS_SAVANNA)) categories.add("savanna");
        if (isIn(biome, BiomeTags.IS_BADLANDS)) categories.add("badlands");
        if (isIn(biome, Tags.Biomes.IS_SANDY)) categories.add("sandy");
        if (isIn(biome, Tags.Biomes.IS_HOT_OVERWORLD)) categories.add("hot");
        if (isIn(biome, BiomeTags.IS_TAIGA)) categories.add("taiga");
        if (isIn(biome, Tags.Biomes.IS_SNOWY)) categories.add("snowy");
        if (isIn(biome, Tags.Biomes.IS_COLD_OVERWORLD)) categories.add("cold");
        if (isIn(biome, Tags.Biomes.IS_SWAMP)) categories.add("swamp");
        if (isIn(biome, Tags.Biomes.IS_MUSHROOM)) categories.add("mushroom");
        if (isIn(biome, BiomeTags.IS_MOUNTAIN)) categories.add("mountain");
        if (isIn(biome, BiomeTags.IS_HILL)) categories.add("hill");

        if (categories.isEmpty()) return Set.of(CATEGORY_PLAINS);
        return categories;
    }

    // --- Helpers ---

    private static boolean isIn(Holder<Biome> biome, TagKey<Biome> tag) {
        try {
            return biome.is(tag);
        } catch (Exception ex) {
            RunicGodsMod.LOGGER.debug("Biome tag lookup failed for {}: {}", tag.location(), ex.getMessage());
            return false;
        }
    }

    private static ResourceLocation uniform(List<GodDefinition> candidates, RandomSource random) {
        return candidates.get(random.nextInt(candidates.size())).id();
    }

    private static ResourceLocation rollWeighted(List<WeightedGod> pool, RandomSource random) {
        int totalWeight = 0;
        for (WeightedGod w : pool) totalWeight += Math.max(0, w.weight);
        if (totalWeight <= 0) {
            return pool.get(random.nextInt(pool.size())).godId();
        }
        int roll = random.nextInt(totalWeight);
        int acc = 0;
        for (WeightedGod w : pool) {
            acc += Math.max(0, w.weight);
            if (roll < acc) return w.godId();
        }
        return pool.get(pool.size() - 1).godId();
    }
}
