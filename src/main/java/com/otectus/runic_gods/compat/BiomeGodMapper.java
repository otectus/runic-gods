package com.otectus.runic_gods.compat;

import com.otectus.runic_gods.RunicGodsMod;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.biome.Biome;
import net.minecraftforge.common.Tags;

import java.util.List;
import java.util.Optional;

/**
 * Assigns a god to a BrassAmber Battletower based on tower type, biome, and a
 * configurable "wildcard" roll that bypasses the biome mapping.
 *
 * Pure logic — no side effects, no Minecraft I/O — so it's unit-testable.
 */
public final class BiomeGodMapper {
    private BiomeGodMapper() {}

    /** All eight gods, in deterministic order. */
    static final List<ResourceLocation> ALL_GODS = List.of(
            rg("aurex"), rg("chronyx"), rg("khelr"), rg("meridian"),
            rg("mortyss"), rg("nyxara"), rg("umbriel"), rg("viren")
    );

    private record WeightedGod(ResourceLocation godId, int weight) {}

    /**
     * Roll a god for the given tower / biome.
     * @param tower the BABT tower type (never null)
     * @param biome the biome at the tower top (may be null; falls back to uniform)
     * @param random the RNG to use
     * @param wildcardChance probability [0,1] of bypassing the mapping and rolling uniformly from all 8
     */
    public static Optional<ResourceLocation> assign(TowerType tower, Holder<Biome> biome,
                                                     RandomSource random, double wildcardChance) {
        if (tower == null) return Optional.empty();

        if (wildcardChance > 0 && random.nextDouble() < wildcardChance) {
            return Optional.of(ALL_GODS.get(random.nextInt(ALL_GODS.size())));
        }

        List<WeightedGod> pool = poolFor(tower, biome);
        if (pool.isEmpty()) {
            // Safety net: uniform over all gods
            return Optional.of(ALL_GODS.get(random.nextInt(ALL_GODS.size())));
        }
        return Optional.of(rollWeighted(pool, random));
    }

    // --- Pools ---

    static List<WeightedGod> poolFor(TowerType tower, Holder<Biome> biome) {
        return switch (tower) {
            case OCEAN, SKY -> uniformPool();
            case CORE -> List.of(entry("khelr", 3), entry("mortyss", 2));
            case NETHER -> List.of(entry("khelr", 2), entry("mortyss", 2), entry("umbriel", 1));
            case END -> List.of(entry("nyxara", 3), entry("umbriel", 2));
            case LAND -> landPool(biome);
        };
    }

    static List<WeightedGod> landPool(Holder<Biome> biome) {
        if (biome == null) return plainsPool();

        if (isIn(biome, BiomeTags.IS_JUNGLE) || isIn(biome, BiomeTags.IS_FOREST)) {
            return List.of(entry("viren", 3), entry("nyxara", 1));
        }
        if (isIn(biome, BiomeTags.IS_SAVANNA) || isIn(biome, BiomeTags.IS_BADLANDS)
                || isIn(biome, Tags.Biomes.IS_SANDY) || isIn(biome, Tags.Biomes.IS_HOT_OVERWORLD)) {
            return List.of(entry("chronyx", 2), entry("khelr", 2), entry("aurex", 1));
        }
        if (isIn(biome, BiomeTags.IS_TAIGA) || isIn(biome, Tags.Biomes.IS_SNOWY)
                || isIn(biome, Tags.Biomes.IS_COLD_OVERWORLD)) {
            return List.of(entry("mortyss", 3), entry("viren", 1));
        }
        if (isIn(biome, Tags.Biomes.IS_SWAMP) || isIn(biome, Tags.Biomes.IS_MUSHROOM)) {
            return List.of(entry("umbriel", 3), entry("nyxara", 2), entry("mortyss", 1));
        }
        if (isIn(biome, BiomeTags.IS_MOUNTAIN) || isIn(biome, BiomeTags.IS_HILL)) {
            return List.of(entry("aurex", 2), entry("khelr", 2), entry("chronyx", 1));
        }
        return plainsPool();
    }

    static List<WeightedGod> plainsPool() {
        return List.of(entry("meridian", 3), entry("aurex", 2), entry("khelr", 1));
    }

    static List<WeightedGod> uniformPool() {
        return ALL_GODS.stream().map(id -> new WeightedGod(id, 1)).toList();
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

    private static WeightedGod entry(String godPath, int weight) {
        return new WeightedGod(rg(godPath), weight);
    }

    private static ResourceLocation rg(String path) {
        return new ResourceLocation(RunicGodsMod.MODID, path);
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
