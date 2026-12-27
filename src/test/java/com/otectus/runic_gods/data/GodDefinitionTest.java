package com.otectus.runic_gods.data;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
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
                "weapon_id": "runic_gods:worldshaper_hammer"
              }
            }
            """;

    @Test
    void parsesCoreFields_fromMinimalJson() {
        JsonObject json = JsonParser.parseString(AUREX_JSON).getAsJsonObject();
        ResourceLocation location = ResourceLocation.fromNamespaceAndPath("runic_gods", "aurex");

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
        GodDefinition god = GodDefinition.fromJson(ResourceLocation.fromNamespaceAndPath("runic_gods", "aurex"), json).orElseThrow();

        assertEquals("umbriel", god.rivals().primary());
        assertEquals("chronyx", god.rivals().secondary());
    }

    @Test
    void parsesFavorThresholds() {
        JsonObject json = JsonParser.parseString(AUREX_JSON).getAsJsonObject();
        GodDefinition god = GodDefinition.fromJson(ResourceLocation.fromNamespaceAndPath("runic_gods", "aurex"), json).orElseThrow();

        assertEquals(10, god.favor().thresholds().initiate());
        assertEquals(35, god.favor().thresholds().devout());
        assertEquals(70, god.favor().thresholds().exalted());
        assertEquals(95, god.favor().thresholds().ascendant());
        assertEquals(2.0, god.favor().decayPerDay());
    }

    @Test
    void parsesWorship() {
        JsonObject json = JsonParser.parseString(AUREX_JSON).getAsJsonObject();
        GodDefinition god = GodDefinition.fromJson(ResourceLocation.fromNamespaceAndPath("runic_gods", "aurex"), json).orElseThrow();

        assertEquals(12, god.worship().prayer().minSeconds());
        assertEquals(300, god.worship().prayer().cooldownSeconds());
        assertEquals(72, god.worship().offering().graceHours());
        assertTrue(god.worship().offering().diminishingReturns());
        assertEquals("crafted_unused_high_quality", god.worship().offering().validator());
    }

    @Test
    void parsesBossStats() {
        JsonObject json = JsonParser.parseString(AUREX_JSON).getAsJsonObject();
        GodDefinition god = GodDefinition.fromJson(ResourceLocation.fromNamespaceAndPath("runic_gods", "aurex"), json).orElseThrow();

        assertEquals(350.0, god.boss().maxHealth());
        assertEquals(12.0, god.boss().armor());
        assertEquals(12.0, god.boss().attackDamage());
        assertEquals(0.26, god.boss().movementSpeed());
        assertEquals(ResourceLocation.fromNamespaceAndPath("runic_gods", "worldshaper_hammer"), god.boss().weaponId());
    }

    @Test
    void appliesDefaults_whenSectionsMissing() {
        JsonObject minimal = JsonParser.parseString("""
                { "schema": 2, "id": "test", "display_name": "Test" }
                """).getAsJsonObject();

        GodDefinition god = GodDefinition.fromJson(ResourceLocation.fromNamespaceAndPath("runic_gods", "test"), minimal).orElseThrow();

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
                        ResourceLocation.fromNamespaceAndPath("runic_gods", godId), json);

                assertTrue(parsed.isPresent(), "Failed to parse " + godId);
                GodDefinition god = parsed.get();
                assertEquals(godId, god.id().getPath(), "id mismatch for " + godId);
                assertFalse(god.displayName().isBlank(), godId + " has blank displayName");
                assertFalse(god.divineDomain().isBlank(), godId + " has blank divineDomain");
                assertTrue(god.boss().maxHealth() > 0, godId + " has non-positive boss HP");
            }
        }
    }

    @Test
    void appliesNewBossKeyDefaults() {
        JsonObject json = JsonParser.parseString(AUREX_JSON).getAsJsonObject();
        GodDefinition god = GodDefinition.fromJson(ResourceLocation.fromNamespaceAndPath("runic_gods", "aurex"), json).orElseThrow();

        assertEquals(ResourceLocation.fromNamespaceAndPath("runic_gods", "melee"), god.boss().combatArchetype());
        assertEquals(ResourceLocation.fromNamespaceAndPath("runic_gods", "creation"), god.boss().abilityProfile());
        assertEquals(ResourceLocation.fromNamespaceAndPath("runic_gods", "entities/god_boss_aurex"), god.boss().lootTable());
        assertEquals(0.25, god.boss().signatureWeaponRepeatChance());
        assertEquals(3, god.boss().signatureWeaponPity());
        assertNull(god.boss().enragedSkinTexture());
    }

    @Test
    void parsesExplicitNewBossKeys() {
        JsonObject json = JsonParser.parseString("""
                {
                  "id": "viren",
                  "divine_domain": "life",
                  "boss": {
                    "combat_archetype": "runic_gods:ranged_bow",
                    "ability_profile": "runic_gods:custom_life",
                    "loot_table": "runic_gods:entities/custom",
                    "weapon_id": "runic_gods:lifewood_bow",
                    "enraged_skin_texture": "runic_gods:textures/entity/boss_viren_enraged.png"
                  }
                }
                """).getAsJsonObject();

        GodDefinition god = GodDefinition.fromJson(ResourceLocation.fromNamespaceAndPath("runic_gods", "viren"), json).orElseThrow();

        assertEquals(ResourceLocation.fromNamespaceAndPath("runic_gods", "ranged_bow"), god.boss().combatArchetype());
        assertEquals(ResourceLocation.fromNamespaceAndPath("runic_gods", "custom_life"), god.boss().abilityProfile());
        assertEquals(ResourceLocation.fromNamespaceAndPath("runic_gods", "entities/custom"), god.boss().lootTable());
        assertEquals(ResourceLocation.fromNamespaceAndPath("runic_gods", "textures/entity/boss_viren_enraged.png"),
                god.boss().enragedSkinTexture());
    }

    @Test
    void appliesSpellEntryTimingDefaults() {
        JsonObject json = JsonParser.parseString("""
                {
                  "id": "khelr",
                  "divine_domain": "war",
                  "boss": { "spell_pool": [ { "spell_id": "irons_spellbooks:fireball" } ] }
                }
                """).getAsJsonObject();

        GodDefinition god = GodDefinition.fromJson(ResourceLocation.fromNamespaceAndPath("runic_gods", "khelr"), json).orElseThrow();
        GodDefinition.SpellEntry entry = god.boss().spellPool().get(0);

        assertEquals(15, entry.telegraphTicks());
        assertFalse(entry.requiresLosAtRelease());
        assertEquals("target", entry.tracking());
        assertFalse(entry.interruptible());
        assertEquals(0, entry.recoveryTicks());
        assertNull(entry.fallbackAbility());
    }

    @Test
    void parsesExplicitSpellEntryTiming() {
        JsonObject json = JsonParser.parseString("""
                {
                  "id": "khelr",
                  "divine_domain": "war",
                  "boss": {
                    "spell_pool": [
                      {
                        "spell_id": "irons_spellbooks:fireball",
                        "telegraph_ticks": 28,
                        "requires_los_at_release": true,
                        "tracking": "locked_position",
                        "interruptible": true,
                        "recovery_ticks": 12,
                        "fallback_ability": "runic_gods:default/nova"
                      }
                    ]
                  }
                }
                """).getAsJsonObject();

        GodDefinition god = GodDefinition.fromJson(ResourceLocation.fromNamespaceAndPath("runic_gods", "khelr"), json).orElseThrow();
        GodDefinition.SpellEntry entry = god.boss().spellPool().get(0);

        assertEquals(28, entry.telegraphTicks());
        assertTrue(entry.requiresLosAtRelease());
        assertEquals("locked_position", entry.tracking());
        assertTrue(entry.interruptible());
        assertEquals(12, entry.recoveryTicks());
        assertEquals(ResourceLocation.fromNamespaceAndPath("runic_gods", "default/nova"), entry.fallbackAbility());
    }

    @Test
    void oldShapeJsonStillLoads() {
        JsonObject json = JsonParser.parseString("""
                {
                  "schema": 1,
                  "id": "legacy",
                  "display_name": "Legacy",
                  "divine_domain": "order",
                  "boss": {
                    "max_health": 200.0,
                    "weapon_id": "minecraft:iron_sword",
                    "spell_pool": [ { "spell_id": "irons_spellbooks:heal", "weight": 3, "range": 20.0 } ]
                  }
                }
                """).getAsJsonObject();

        GodDefinition god = GodDefinition.fromJson(ResourceLocation.fromNamespaceAndPath("runic_gods", "legacy"), json).orElseThrow();

        assertEquals(200.0, god.boss().maxHealth());
        assertEquals(ResourceLocation.fromNamespaceAndPath("runic_gods", "melee"), god.boss().combatArchetype());
        assertEquals(ResourceLocation.fromNamespaceAndPath("runic_gods", "order"), god.boss().abilityProfile());
        assertEquals(3, god.boss().spellPool().get(0).weight());
        assertEquals(15, god.boss().spellPool().get(0).telegraphTicks());
    }

    @Test
    void enrageMultipliersDefaultToOneWhenOmitted() {
        JsonObject json = JsonParser.parseString("""
                {
                  "id": "plain",
                  "divine_domain": "order",
                  "boss": {
                    "max_health": 200.0,
                    "phases": { "enrage_health_percent": 0.25 }
                  }
                }
                """).getAsJsonObject();

        GodDefinition god = GodDefinition.fromJson(ResourceLocation.fromNamespaceAndPath("runic_gods", "plain"), json).orElseThrow();

        // No second pressure axis unless a datapack asks for one.
        assertEquals(1.0, god.boss().enrageDamageMultiplier());
        assertEquals(1.0, god.boss().enrageSpeedMultiplier());
    }

    @Test
    void malformedWeaponIdThrows() {
        JsonObject json = JsonParser.parseString("""
                {
                  "id": "broken",
                  "divine_domain": "chaos",
                  "boss": { "weapon_id": "NOT A VALID ID" }
                }
                """).getAsJsonObject();

        assertThrows(JsonParseException.class,
                () -> GodDefinition.fromJson(ResourceLocation.fromNamespaceAndPath("runic_gods", "broken"), json));
    }

    @Test
    void rigDefaultsToTheSharedRigWhenAbsent() {
        JsonObject json = JsonParser.parseString(AUREX_JSON).getAsJsonObject();
        GodDefinition god = GodDefinition.fromJson(ResourceLocation.fromNamespaceAndPath("runic_gods", "aurex"), json).orElseThrow();

        assertEquals("god_boss", god.boss().rig());
        assertEquals(ResourceLocation.fromNamespaceAndPath("runic_gods", "geo/god_boss.geo.json"), god.modelResource());
        assertEquals(ResourceLocation.fromNamespaceAndPath("runic_gods", "animations/god_boss.animation.json"),
                god.animationResource());
    }

    @Test
    void explicitRigResolvesToItsOwnGeoAndAnimation() {
        JsonObject json = JsonParser.parseString("""
                {
                  "id": "khelr",
                  "divine_domain": "war",
                  "boss": { "rig": "khelr" }
                }
                """).getAsJsonObject();

        GodDefinition god = GodDefinition.fromJson(ResourceLocation.fromNamespaceAndPath("runic_gods", "khelr"), json).orElseThrow();

        assertEquals("khelr", god.boss().rig());
        assertEquals(ResourceLocation.fromNamespaceAndPath("runic_gods", "geo/khelr.geo.json"), god.modelResource());
        assertEquals(ResourceLocation.fromNamespaceAndPath("runic_gods", "animations/khelr.animation.json"),
                god.animationResource());
    }

    @Test
    void rigResourcesFollowTheGodsOwnNamespace() {
        JsonObject json = JsonParser.parseString("""
                {
                  "id": "othermod:borrowed",
                  "divine_domain": "order",
                  "boss": { "rig": "borrowed" }
                }
                """).getAsJsonObject();

        GodDefinition god = GodDefinition.fromJson(ResourceLocation.fromNamespaceAndPath("othermod", "borrowed"), json).orElseThrow();

        assertEquals(ResourceLocation.fromNamespaceAndPath("othermod", "geo/borrowed.geo.json"), god.modelResource());
        assertEquals(ResourceLocation.fromNamespaceAndPath("othermod", "animations/borrowed.animation.json"),
                god.animationResource());
    }

    @Test
    void aDatapackGodWithoutARigUsesTheSharedRigThatShipsWithTheMod() {
        JsonObject json = JsonParser.parseString("""
                {
                  "id": "othermod:plain",
                  "divine_domain": "life"
                }
                """).getAsJsonObject();

        GodDefinition god = GodDefinition.fromJson(ResourceLocation.fromNamespaceAndPath("othermod", "plain"), json).orElseThrow();

        assertEquals(ResourceLocation.fromNamespaceAndPath("runic_gods", "geo/god_boss.geo.json"), god.modelResource());
        assertEquals(ResourceLocation.fromNamespaceAndPath("runic_gods", "animations/god_boss.animation.json"),
                god.animationResource());
    }
}
