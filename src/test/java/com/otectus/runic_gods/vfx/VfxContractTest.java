package com.otectus.runic_gods.vfx;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import static org.junit.jupiter.api.Assertions.*;

class VfxContractTest {
    @Test void budgetNeverOverrunsPerOwnerOrGlobalCap() {
        VfxBudget budget = new VfxBudget();
        assertEquals(48, budget.claim(10, 1, 100, 80, 48));
        assertEquals(0, budget.claim(10, 1, 20, 80, 48));
        assertEquals(32, budget.claim(10, 2, 100, 80, 48));
        assertEquals(0, budget.claim(10, 3, 100, 80, 48));
        assertEquals(48, budget.claim(11, 1, 100, 80, 48));
        budget.clear();
        assertEquals(48, budget.claim(11, 1, 100, 80, 48));
    }

    @Test void minimumTierAndMinecraftMinimumEmitNoCosmetics() {
        assertEquals(0, VfxBudget.scale(64, 0, 100, 0));
        assertEquals(0, VfxBudget.scale(64, 100, 0, 0));
        assertEquals(28, VfxBudget.scale(64, 45, 100, 0));
        assertEquals(12, VfxBudget.scale(64, 45, 45, 0));
        assertEquals(16, VfxBudget.scale(64, 100, 100, 3000));
    }

    @Test void packetsRejectUnboundedAndNonfiniteVisualData() {
        for (double invalid : new double[]{Double.NaN, Double.POSITIVE_INFINITY, 30_000_001}) {
            assertThrows(IllegalArgumentException.class, () -> VfxBounds.position(invalid, 0, 0));
        }
        assertThrows(IllegalArgumentException.class, () -> VfxBounds.position(0, 4097, 0));
        assertThrows(IllegalArgumentException.class, () -> VfxBounds.extent(Float.NaN, 1));
        assertThrows(IllegalArgumentException.class, () -> VfxBounds.extent(65, 1));
        assertThrows(IllegalArgumentException.class, () -> VfxBounds.extent(1, 1201));
        assertThrows(IllegalArgumentException.class, () -> VfxBounds.text("x".repeat(65), 64));
        assertDoesNotThrow(() -> VfxBounds.extent(64, 1200));
    }

    @Test void deterministicExpansionSeedDependsOnOwnerTimeAndAbility() {
        long seed = VfxBounds.seed(100, 5, "clock_strike");
        assertEquals(seed, VfxBounds.seed(100, 5, "clock_strike"));
        assertNotEquals(seed, VfxBounds.seed(101, 5, "clock_strike"));
        assertNotEquals(seed, VfxBounds.seed(100, 6, "clock_strike"));
        assertNotEquals(seed, VfxBounds.seed(100, 5, "clock_echo"));
    }

    @Test void attackTellsSurviveHazardSaturationAndHaveAnIndependentBudget() {
        record Entry(int ownerId, VfxEvent event) implements VfxAdmission.Entry {}
        var entries = new java.util.ArrayList<Entry>();
        for (int i = 0; i < VfxAdmission.COSMETICS_PER_OWNER; i++) entries.add(new Entry(1, VfxEvent.IDLE));
        assertEquals(0, VfxAdmission.victim(entries, 1, VfxEvent.WEAPON));
        assertEquals(VfxAdmission.REJECT, VfxAdmission.victim(entries, 1, VfxEvent.IDLE));
        assertEquals(VfxAdmission.ACCEPT, VfxAdmission.victim(entries, 1, VfxEvent.TELEGRAPH));
        entries.clear();
        for (int i = 0; i < VfxAdmission.DANGER_PER_OWNER; i++) entries.add(new Entry(1, VfxEvent.HAZARD));
        assertEquals(0, VfxAdmission.victim(entries, 1, VfxEvent.TELEGRAPH));
        entries.set(0, new Entry(1, VfxEvent.TELEGRAPH));
        assertEquals(1, VfxAdmission.victim(entries, 1, VfxEvent.HAZARD));
        entries.replaceAll(entry -> new Entry(1, VfxEvent.TELEGRAPH));
        assertEquals(VfxAdmission.REJECT, VfxAdmission.victim(entries, 1, VfxEvent.HAZARD));
        assertEquals(0, VfxAdmission.victim(entries, 1, VfxEvent.TELEGRAPH));
        entries.clear();
        for (int i = 0; i < VfxAdmission.DANGER_GLOBAL; i++) entries.add(new Entry(i, VfxEvent.HAZARD));
        assertEquals(0, VfxAdmission.victim(entries, 999, VfxEvent.TELEGRAPH));
        assertTrue(VfxAdmission.DANGER_PER_OWNER > 64 + 64 + 8,
                "Clouds, pending fields and arena edges must leave room for the committed tell");
    }

    @Test void authoredPantheonHasEightDistinctSilhouettesAndDomainFallbacks() throws Exception {
        String[][] gods = {{"aurex", "creation"}, {"chronyx", "time"}, {"khelr", "war"}, {"meridian", "order"},
                {"mortyss", "death"}, {"nyxara", "arcana"}, {"umbriel", "chaos"}, {"viren", "life"}};
        Path root = Path.of("src/main/resources/assets/runic_gods/vfx");
        Set<VfxProfile.Pattern> patterns = new HashSet<>();
        for (String[] god : gods) {
            VfxProfile profile = VfxProfile.parse(JsonParser.parseString(Files.readString(root.resolve(god[0] + ".json"))).getAsJsonObject());
            VfxProfile fallback = VfxProfile.parse(JsonParser.parseString(Files.readString(root.resolve("domains/" + god[1] + ".json"))).getAsJsonObject());
            assertEquals(profile.base(), fallback.base());
            patterns.add(profile.base().pattern());
            for (VfxEvent event : VfxEvent.values()) assertNotNull(profile.resolve("custom:ability", "CASTING", event));
        }
        assertEquals(8, patterns.size());
        assertNotNull(VfxProfile.parse(JsonParser.parseString(Files.readString(root.resolve("default.json"))).getAsJsonObject()));
    }

    @Test void profileOverridesAndMalformedDefaultsAreValidated() {
        VfxProfile profile = VfxProfile.parse(JsonParser.parseString("""
                {"particle_count":12,"overrides":{"event:telegraph":{"particle_count":6},
                "state:enraged":{"particle_count":20},"ability:slam/event:telegraph":{"particle_count":8}}}
                """).getAsJsonObject());
        assertEquals(8, profile.resolve("slam", "ENRAGED", VfxEvent.TELEGRAPH).count());
        assertEquals(6, profile.resolve("beam", "ENRAGED", VfxEvent.TELEGRAPH).count());
        assertEquals(20, profile.resolve("beam", "ENRAGED", VfxEvent.ATTACK).count());
        for (String invalid : new String[]{"{\"scale\":999}", "{\"color\":\"gold\"}", "{\"pattern\":\"bad\"}",
                "{\"particle_count\":1.2}", "{\"lifetime_ticks\":401}", "{\"opacity\":1}"}) {
            assertThrows(RuntimeException.class, () -> VfxProfile.parse(JsonParser.parseString(invalid).getAsJsonObject()));
        }
    }

    @Test void lodestoneImportsRemainClientOnlyAndReleaseIsPinned() throws Exception {
        try (var paths = Files.walk(Path.of("src/main/java"))) {
            for (Path path : paths.filter(file -> file.toString().endsWith(".java")).toList()) {
                if (!path.toString().replace('\\', '/').contains("/client/")) {
                    assertFalse(Files.readString(path).contains("import team.lodestar"), path.toString());
                }
            }
        }
        String properties = Files.readString(Path.of("gradle.properties"));
        assertTrue(properties.contains("lodestone_file_id=6213794"));
        assertTrue(properties.contains("lodestone_version=1.20.1-1.6.4.1"));
        String metadata = Files.readString(Path.of("src/main/resources/META-INF/mods.toml")).replace("\r\n", "\n");
        assertTrue(metadata.contains("modId=\"lodestone\"\nmandatory=true"));
    }
}
