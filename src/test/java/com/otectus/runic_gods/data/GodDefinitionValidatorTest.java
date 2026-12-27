package com.otectus.runic_gods.data;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.otectus.runic_gods.data.validation.Diagnostic;
import com.otectus.runic_gods.data.validation.GodDefinitionValidator;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Exercises the validation rules with fake registries, so each rule can fail on
 * its own without a running game.
 */
class GodDefinitionValidatorTest {

    private static final ResourceLocation FILE_ID = ResourceLocation.fromNamespaceAndPath("runic_gods", "aurex");

    /** A definition that every rule accepts; each test mutates one field of it. */
    private static final String BASELINE = """
            {
              "schema": 2,
              "id": "aurex",
              "display_name": "Aurex",
              "divine_domain": "creation",
              "boss": {
                "weapon_id": "runic_gods:worldshaper_hammer",
                "fallback_weapon_id": "minecraft:golden_sword",
                "skin_texture": "runic_gods:textures/entity/boss_aurex.png",
                "combat_archetype": "runic_gods:melee",
                "ability_profile": "runic_gods:creation",
                "spell_pool": [
                  {
                    "spell_id": "irons_spellbooks:blaze_storm",
                    "fallback_ability": "runic_gods:creation/shockwave"
                  }
                ],
                "spawn_tags": ["tower:land", "biome:plains=2"],
                "phases": { "enrage_health_percent": 0.25 }
              }
            }
            """;

    private static final Set<ResourceLocation> ITEMS = Set.of(
            ResourceLocation.fromNamespaceAndPath("runic_gods", "worldshaper_hammer"),
            ResourceLocation.fromNamespaceAndPath("minecraft", "golden_sword"),
            ResourceLocation.fromNamespaceAndPath("simplyswords", "emberwood_sword")
    );
    private static final Set<String> MODS = Set.of("minecraft", "runic_gods", "simplyswords");
    private static final Set<ResourceLocation> ARCHETYPES = Set.of(
            ResourceLocation.fromNamespaceAndPath("runic_gods", "melee"),
            ResourceLocation.fromNamespaceAndPath("runic_gods", "caster")
    );
    private static final Set<ResourceLocation> PROFILES = Set.of(
            ResourceLocation.fromNamespaceAndPath("runic_gods", "default"),
            ResourceLocation.fromNamespaceAndPath("runic_gods", "creation")
    );
    private static final Set<ResourceLocation> ACTIONS = Set.of(
            ResourceLocation.fromNamespaceAndPath("runic_gods", "creation/shockwave")
    );

    @Test
    void cleanBaselineProducesNoDiagnostics() {
        assertEquals(List.of(), validate(BASELINE));
    }

    @Test
    void missingWeaponInALoadedNamespaceIsAnError() {
        List<Diagnostic> found = validate(replace(BASELINE,
                "runic_gods:worldshaper_hammer", "runic_gods:missing_test_weapon"));
        assertEquals(1, found.size(), found.toString());
        assertEquals(Diagnostic.Level.ERROR, found.get(0).level());
        assertEquals("boss.weapon_id", found.get(0).field());
    }

    @Test
    void missingWeaponInAnUnloadedNamespaceIsOnlyAWarning() {
        List<Diagnostic> found = validate(replace(BASELINE,
                "runic_gods:worldshaper_hammer", "someothermod:soul_axe"));
        assertEquals(1, found.size(), found.toString());
        assertEquals(Diagnostic.Level.WARN, found.get(0).level());
        assertEquals("boss.weapon_id", found.get(0).field());
    }

    @Test
    void bothWeaponIdsMissingIsAnError() {
        String json = replace(replace(BASELINE,
                "runic_gods:worldshaper_hammer", "someothermod:soul_axe"),
                "minecraft:golden_sword", "minecraft:soul_sword");
        List<Diagnostic> found = validate(json);
        assertEquals(1, found.size(), found.toString());
        assertEquals(Diagnostic.Level.ERROR, found.get(0).level());
        assertEquals("boss.weapon_id", found.get(0).field());
    }

    @Test
    void unknownCombatArchetypeIsAnError() {
        List<Diagnostic> found = validate(replace(BASELINE,
                "runic_gods:melee", "runic_gods:brawler"));
        assertEquals(1, found.size(), found.toString());
        assertEquals(Diagnostic.Level.ERROR, found.get(0).level());
        assertEquals("boss.combat_archetype", found.get(0).field());
    }

    @Test
    void unknownAbilityProfileIsAnError() {
        List<Diagnostic> found = validate(replace(BASELINE,
                "\"ability_profile\": \"runic_gods:creation\"", "\"ability_profile\": \"runic_gods:forging\""));
        assertEquals(1, found.size(), found.toString());
        assertEquals(Diagnostic.Level.ERROR, found.get(0).level());
        assertEquals("boss.ability_profile", found.get(0).field());
    }

    @Test
    void unknownFallbackAbilityIsAnError() {
        List<Diagnostic> found = validate(replace(BASELINE,
                "runic_gods:creation/shockwave", "runic_gods:creation/earthquake"));
        assertEquals(1, found.size(), found.toString());
        assertEquals(Diagnostic.Level.ERROR, found.get(0).level());
        assertEquals("boss.spell_pool[0].fallback_ability", found.get(0).field());
    }

    @Test
    void enrageHealthPercentAboveOneIsAnError() {
        List<Diagnostic> found = validate(replace(BASELINE,
                "\"enrage_health_percent\": 0.25", "\"enrage_health_percent\": 1.5"));
        assertEquals(1, found.size(), found.toString());
        assertEquals(Diagnostic.Level.ERROR, found.get(0).level());
        assertEquals("boss.phases.enrage_health_percent", found.get(0).field());
    }

    @Test
    void idThatDisagreesWithItsFileIsAnError() {
        List<Diagnostic> found = validate(replace(BASELINE, "\"id\": \"aurex\"", "\"id\": \"khelr\""));
        assertEquals(1, found.size(), found.toString());
        assertEquals(Diagnostic.Level.ERROR, found.get(0).level());
        assertEquals("id", found.get(0).field());
    }

    @Test
    void unknownSpellIdWarnsWhenASpellProviderIsPresent() {
        GodDefinitionValidator validator = new GodDefinitionValidator(
                ITEMS::contains, MODS::contains, id -> false,
                ARCHETYPES, PROFILES, ACTIONS::contains);

        List<Diagnostic> found = validator.validate(FILE_ID, parse(BASELINE));
        assertEquals(1, found.size(), found.toString());
        assertEquals(Diagnostic.Level.WARN, found.get(0).level());
        assertEquals("boss.spell_pool[0].spell_id", found.get(0).field());
    }

    @Test
    void malformedSpawnTagWarns() {
        List<Diagnostic> found = validate(replace(BASELINE,
                "\"tower:land\", \"biome:plains=2\"", "\"dimension:nether\", \"biome:plains=lots\""));
        assertEquals(2, found.size(), found.toString());
        assertTrue(found.stream().allMatch(d -> d.level() == Diagnostic.Level.WARN), found.toString());
        assertTrue(found.stream().allMatch(d -> d.field().equals("boss.spawn_tags")), found.toString());
    }

    @Test
    void errorFormatsAsTheDocumentedLine() {
        Diagnostic diagnostic = Diagnostic.error(FILE_ID, "boss.weapon_id",
                "references missing item runic_gods:missing_test_weapon");
        assertEquals("runic_gods data: [ERROR] runic_gods:aurex | boss.weapon_id "
                + "| references missing item runic_gods:missing_test_weapon", diagnostic.format());
    }

    @Test
    void rigWithNoGeoOrAnimationWarns() {
        List<Diagnostic> found = validate(withRig("nonexistent_rig"));
        assertEquals(1, found.size(), found.toString());
        assertEquals(Diagnostic.Level.WARN, found.get(0).level());
        assertEquals("boss.rig", found.get(0).field());
    }

    @Test
    void theSharedRigIsNeverChecked() {
        assertTrue(validate(withRig("god_boss")).isEmpty(), "explicit shared rig must not diagnose");
    }

    @Test
    void aRigThatShipsBothHalvesIsAccepted() {
        assertTrue(validate(withRig("khelr")).isEmpty(), "khelr ships both rig files");
    }

    // --- Fixtures ---

    /** Runs the rules with no spell provider, the common case on a vanilla-ish server. */
    private static List<Diagnostic> validate(String json) {
        Predicate<ResourceLocation> noSpellProvider = null;
        GodDefinitionValidator validator = new GodDefinitionValidator(
                ITEMS::contains, MODS::contains, noSpellProvider,
                ARCHETYPES, PROFILES, ACTIONS::contains);
        return validator.validate(FILE_ID, parse(json));
    }

    private static GodDefinition parse(String json) {
        JsonObject object = JsonParser.parseString(json).getAsJsonObject();
        Optional<GodDefinition> parsed = GodDefinition.fromJson(FILE_ID, object);
        assertTrue(parsed.isPresent(), "baseline failed to parse");
        return parsed.get();
    }

    /** The baseline with a {@code boss.rig} of the given name. */
    private static String withRig(String rig) {
        return replace(BASELINE, "\"weapon_id\"", "\"rig\": \"" + rig + "\", \"weapon_id\"");
    }

    private static String replace(String json, String from, String to) {
        assertTrue(json.contains(from), "fixture does not contain '" + from + "'");
        return json.replace(from, to);
    }
}
