package com.otectus.runic_gods.compat;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for {@link BiomeGodMapper}. We exercise the tower-only branches
 * (biome lookup is {@code null}-tolerant in those, so no mocked {@code Holder<Biome>}
 * is required) and the wildcard path.
 */
class BiomeGodMapperTest {

    private static final double NO_WILDCARD = 0.0;

    @Test
    void assign_core_rolls_from_core_pool() {
        RandomSource random = seeded(123);
        Optional<ResourceLocation> result = BiomeGodMapper.assign(TowerType.CORE, null, random, NO_WILDCARD);

        assertTrue(result.isPresent());
        ResourceLocation rg = result.get();
        assertEquals("runic_gods", rg.getNamespace());
        assertTrue("khelr".equals(rg.getPath()) || "mortyss".equals(rg.getPath()),
                "CORE pool must be khelr or mortyss, got " + rg.getPath());
    }

    @Test
    void assign_end_rolls_from_end_pool() {
        RandomSource random = seeded(7);
        Optional<ResourceLocation> result = BiomeGodMapper.assign(TowerType.END, null, random, NO_WILDCARD);

        assertTrue(result.isPresent());
        String path = result.get().getPath();
        assertTrue("nyxara".equals(path) || "umbriel".equals(path), "END pool must be nyxara or umbriel, got " + path);
    }

    @Test
    void assign_nether_rolls_from_nether_pool() {
        RandomSource random = seeded(42);
        Optional<ResourceLocation> result = BiomeGodMapper.assign(TowerType.NETHER, null, random, NO_WILDCARD);

        assertTrue(result.isPresent());
        String path = result.get().getPath();
        assertTrue("khelr".equals(path) || "mortyss".equals(path) || "umbriel".equals(path),
                "NETHER pool must be khelr/mortyss/umbriel, got " + path);
    }

    @Test
    void assign_ocean_is_uniform_over_all_gods() {
        // 200 rolls; every one of the 8 gods should appear at least once.
        java.util.Set<String> seen = new java.util.HashSet<>();
        RandomSource random = seeded(9001);
        for (int i = 0; i < 200; i++) {
            BiomeGodMapper.assign(TowerType.OCEAN, null, random, NO_WILDCARD)
                    .ifPresent(rg -> seen.add(rg.getPath()));
        }
        assertEquals(8, seen.size(), "OCEAN pool should include every god; saw only: " + seen);
    }

    @Test
    void assign_sky_is_uniform_over_all_gods() {
        java.util.Set<String> seen = new java.util.HashSet<>();
        RandomSource random = seeded(12345);
        for (int i = 0; i < 200; i++) {
            BiomeGodMapper.assign(TowerType.SKY, null, random, NO_WILDCARD)
                    .ifPresent(rg -> seen.add(rg.getPath()));
        }
        assertEquals(8, seen.size(), "SKY pool should include every god; saw only: " + seen);
    }

    @Test
    void assign_land_with_null_biome_falls_back_to_plains_pool() {
        RandomSource random = seeded(17);
        Optional<ResourceLocation> result = BiomeGodMapper.assign(TowerType.LAND, null, random, NO_WILDCARD);

        assertTrue(result.isPresent());
        String path = result.get().getPath();
        assertTrue("meridian".equals(path) || "aurex".equals(path) || "khelr".equals(path),
                "LAND/plains pool must be meridian/aurex/khelr, got " + path);
    }

    @Test
    void assign_wildcard_always_fires_at_1_0() {
        // At wildcardChance = 1.0, every roll bypasses the mapping and picks uniformly
        // from all 8 gods — so over enough rolls we should see every god.
        java.util.Set<String> seen = new java.util.HashSet<>();
        RandomSource random = seeded(555);
        for (int i = 0; i < 200; i++) {
            BiomeGodMapper.assign(TowerType.CORE, null, random, 1.0)
                    .ifPresent(rg -> seen.add(rg.getPath()));
        }
        assertEquals(8, seen.size(),
                "wildcardChance=1.0 should produce uniform rolls across all 8 gods; saw only: " + seen);
    }

    @Test
    void assign_wildcard_zero_never_fires() {
        // At wildcardChance = 0.0, rolls must stay within the tower pool.
        RandomSource random = seeded(1);
        for (int i = 0; i < 50; i++) {
            Optional<ResourceLocation> result = BiomeGodMapper.assign(TowerType.END, null, random, 0.0);
            assertTrue(result.isPresent());
            String path = result.get().getPath();
            assertTrue("nyxara".equals(path) || "umbriel".equals(path),
                    "wildcardChance=0 must stay in END pool, got " + path);
        }
    }

    @Test
    void assign_unknown_tower_returns_empty() {
        RandomSource random = seeded(0);
        Optional<ResourceLocation> result = BiomeGodMapper.assign(null, null, random, NO_WILDCARD);
        assertTrue(result.isEmpty());
    }

    @Test
    void all_gods_list_is_stable() {
        assertEquals(8, BiomeGodMapper.ALL_GODS.size());
        BiomeGodMapper.ALL_GODS.forEach(rg -> assertEquals("runic_gods", rg.getNamespace()));
    }

    private static RandomSource seeded(long seed) {
        return RandomSource.create(seed);
    }
}
