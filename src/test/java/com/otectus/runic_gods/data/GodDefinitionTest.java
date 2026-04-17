package com.otectus.runic_gods.data;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class GodDefinitionTest {

    private static final String AUREX_JSON = """
            {
              "schema": 2,
              "id": "aurex",
              "display_name": "Aurex",
              "gender": "male",
              "domains": ["creation", "form", "crafting"],
              "philosophy": "What is made must endure.",
              "divine_domain": "creation",
              "rivals": { "primary": "umbriel", "secondary": "chronyx" },
              "binding": {
                "rune_item": "runic_gods:rune",
                "monument": { "block": "runic_gods:monument", "variant": "aurex" }
              },
              "favor": {
                "thresholds": { "initiate": 10, "devout": 35, "exalted": 70, "ascendant": 95 },
                "decay_per_day": 2.0
              },
              "worship": {
                "prayer": { "min_seconds": 12, "cooldown_seconds": 300 },
                "offering": { "grace_hours": 72, "diminishing_returns": true, "validator": "crafted_unused_high_quality" }
              },
              "boss": {
                "max_health": 350.0,
                "armor": 12.0,
                "attack_damage": 12.0,
                "movement_speed": 0.26,
                "weapon_id": "runic_gods:warhammer_of_creation"
              }
            }
            """;

    @Test
    void parsesCoreFields_fromMinimalJson() {
        JsonObject json = JsonParser.parseString(AUREX_JSON).getAsJsonObject();
        ResourceLocation location = new ResourceLocation("runic_gods", "aurex");

        Optional<GodDefinition> parsed = GodDefinition.fromJson(location, json);
        assertTrue(parsed.isPresent());

        GodDefinition god = parsed.get();
        assertEquals(2, god.schema());
        assertEquals("runic_gods", god.id().getNamespace());
        assertEquals("aurex", god.id().getPath());
        assertEquals("Aurex", god.displayName());
        assertEquals("male", god.gender());
        assertEquals(List.of("creation", "form", "crafting"), god.domains());
        assertEquals("What is made must endure.", god.philosophy());
        assertEquals("creation", god.divineDomain());
    }

    @Test
    void parsesRivals() {
        JsonObject json = JsonParser.parseString(AUREX_JSON).getAsJsonObject();
        GodDefinition god = GodDefinition.fromJson(new ResourceLocation("runic_gods", "aurex"), json).orElseThrow();

        assertEquals("umbriel", god.rivals().primary());
        assertEquals("chronyx", god.rivals().secondary());
    }

    @Test
    void parsesFavorThresholds() {
        JsonObject json = JsonParser.parseString(AUREX_JSON).getAsJsonObject();
        GodDefinition god = GodDefinition.fromJson(new ResourceLocation("runic_gods", "aurex"), json).orElseThrow();

        assertEquals(10, god.favor().thresholds().initiate());
        assertEquals(35, god.favor().thresholds().devout());
        assertEquals(70, god.favor().thresholds().exalted());
        assertEquals(95, god.favor().thresholds().ascendant());
        assertEquals(2.0, god.favor().decayPerDay());
    }

    @Test
    void parsesWorship() {
        JsonObject json = JsonParser.parseString(AUREX_JSON).getAsJsonObject();
        GodDefinition god = GodDefinition.fromJson(new ResourceLocation("runic_gods", "aurex"), json).orElseThrow();

        assertEquals(12, god.worship().prayer().minSeconds());
        assertEquals(300, god.worship().prayer().cooldownSeconds());
        assertEquals(72, god.worship().offering().graceHours());
        assertTrue(god.worship().offering().diminishingReturns());
        assertEquals("crafted_unused_high_quality", god.worship().offering().validator());
    }

    @Test
    void parsesBossStats() {
        JsonObject json = JsonParser.parseString(AUREX_JSON).getAsJsonObject();
        GodDefinition god = GodDefinition.fromJson(new ResourceLocation("runic_gods", "aurex"), json).orElseThrow();

        assertEquals(350.0, god.boss().maxHealth());
        assertEquals(12.0, god.boss().armor());
        assertEquals(12.0, god.boss().attackDamage());
        assertEquals(0.26, god.boss().movementSpeed());
        assertEquals("runic_gods:warhammer_of_creation", god.boss().weaponId());
    }

    @Test
    void appliesDefaults_whenSectionsMissing() {
        JsonObject minimal = JsonParser.parseString("""
                { "schema": 2, "id": "test", "display_name": "Test" }
                """).getAsJsonObject();

        GodDefinition god = GodDefinition.fromJson(new ResourceLocation("runic_gods", "test"), minimal).orElseThrow();

        assertEquals(10, god.favor().thresholds().initiate());
        assertEquals(2.0, god.favor().decayPerDay());
        assertEquals(300.0, god.boss().maxHealth());
    }

    @Test
    void allCanonicalGodsParse() throws Exception {
        String[] godIds = {"aurex", "chronyx", "khelr", "meridian", "mortyss", "nyxara", "umbriel", "viren"};

        for (String godId : godIds) {
            String path = "/data/runic_gods/runic_gods/gods/" + godId + ".json";
            try (InputStream in = getClass().getResourceAsStream(path)) {
                assertNotNull(in, "Missing canonical god JSON on classpath: " + path);
                JsonElement element = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8));
                JsonObject json = element.getAsJsonObject();

                Optional<GodDefinition> parsed = GodDefinition.fromJson(
                        new ResourceLocation("runic_gods", godId), json);

                assertTrue(parsed.isPresent(), "Failed to parse " + godId);
                GodDefinition god = parsed.get();
                assertEquals(godId, god.id().getPath(), "id mismatch for " + godId);
                assertFalse(god.displayName().isBlank(), godId + " has blank displayName");
                assertFalse(god.divineDomain().isBlank(), godId + " has blank divineDomain");
                assertTrue(god.boss().maxHealth() > 0, godId + " has non-positive boss HP");
            }
        }
    }
}
