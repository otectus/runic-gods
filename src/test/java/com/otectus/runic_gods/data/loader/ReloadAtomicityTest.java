package com.otectus.runic_gods.data.loader;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.otectus.runic_gods.data.DataSnapshot;
import com.otectus.runic_gods.data.RunicGodsDataManager;
import com.otectus.runic_gods.data.validation.GodDefinitionValidator;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.*;

/**
 * RG-015: five independent reload listeners could not be ordered into one
 * commit, so a tick could see new gods against old effects, and a rejected god
 * still committed the rest of the pack. One snapshot, one swap — and in strict
 * mode a validator error must leave the previous snapshot entirely untouched.
 */
class ReloadAtomicityTest {

    private static final Gson GSON = new Gson();

    private static final Set<ResourceLocation> ITEMS = Set.of(
            ResourceLocation.fromNamespaceAndPath("runic_gods", "worldshaper_hammer"),
            ResourceLocation.fromNamespaceAndPath("minecraft", "golden_sword")
    );
    private static final Set<String> MODS = Set.of("minecraft", "runic_gods");
    private static final Set<ResourceLocation> ARCHETYPES = Set.of(ResourceLocation.fromNamespaceAndPath("runic_gods", "melee"));
    private static final Set<ResourceLocation> PROFILES = Set.of(ResourceLocation.fromNamespaceAndPath("runic_gods", "creation"));
    private static final Set<ResourceLocation> ACTIONS = Set.of(ResourceLocation.fromNamespaceAndPath("runic_gods", "creation/shockwave"));

    /** A god whose declared id matches its file, so it validates clean. */
    private static final String GOOD_GOD = god("aurex");

    /**
     * The same definition filed under a different name. The id/file mismatch is
     * a hard validator error, which is what strict mode must refuse to commit.
     */
    private static final String MISFILED_GOD = god("aurex");

    private static String god(String id) {
        return """
                {
                  "schema": 2,
                  "id": "%s",
                  "display_name": "Aurex",
                  "divine_domain": "creation",
                  "worship": { "offering": { "validator": "runic_gods:nature_offering" } },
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
                    "spawn_tags": ["tower:land"],
                    "phases": { "enrage_health_percent": 0.25 }
                  }
                }
                """.formatted(id);
    }

    @Test
    void strictValidatorErrorLeavesThePreviousSnapshotFullyLive() {
        RunicGodsReloadListener listener = listener(true);

        // First reload: one clean god plus a monument, committed together.
        listener.apply(raw(
                Map.of(ResourceLocation.fromNamespaceAndPath("runic_gods", "aurex"), json(GOOD_GOD)),
                Map.of(ResourceLocation.fromNamespaceAndPath("runic_gods", "nature_offering"),
                        json("{\"schema\":1,\"id\":\"nature_offering\",\"type\":\"item_rule\",\"rules\":{}}")),
                Map.of(ResourceLocation.fromNamespaceAndPath("runic_gods", "shrine"),
                        json("{\"schema\":1,\"id\":\"shrine\"}")),
                Map.of()), null, null);

        DataSnapshot good = RunicGodsDataManager.getSnapshot();
        assertEquals(1, good.gods().size());
        assertEquals(1, good.offeringValidators().size());
        assertEquals(1, good.monuments().size());

        // Second reload: a misfiled god (id does not match its file) plus data
        // that would otherwise have been perfectly loadable.
        listener.apply(raw(
                Map.of(ResourceLocation.fromNamespaceAndPath("runic_gods", "not_aurex"), json(MISFILED_GOD)),
                Map.of(),
                Map.of(ResourceLocation.fromNamespaceAndPath("runic_gods", "other_shrine"),
                        json("{\"schema\":1,\"id\":\"other_shrine\"}")),
                Map.of()), null, null);

        DataSnapshot after = RunicGodsDataManager.getSnapshot();
        assertEquals(good.generation(), after.generation(), "a rejected reload must not bump the generation");
        assertEquals(good.gods(), after.gods());
        assertEquals(good.offeringValidators(), after.offeringValidators(),
                "validators must not be replaced when the god set was rejected");
        assertEquals(good.monuments(), after.monuments(),
                "monuments must not be replaced when the god set was rejected");
        assertFalse(after.monuments().containsKey(ResourceLocation.fromNamespaceAndPath("runic_gods", "other_shrine")),
                "the aborted reload leaked a monument into the live snapshot");
    }

    @Test
    void unsupportedValidatorTypeAbortsTheCommitInStrictMode() {
        RunicGodsReloadListener listener = listener(true);

        listener.apply(raw(
                Map.of(ResourceLocation.fromNamespaceAndPath("runic_gods", "aurex"), json(GOOD_GOD)),
                validators(), Map.of(), Map.of()), null, null);
        DataSnapshot before = RunicGodsDataManager.getSnapshot();

        Map<ResourceLocation, JsonElement> withBogus = new java.util.HashMap<>(validators());
        withBogus.put(ResourceLocation.fromNamespaceAndPath("runic_gods", "bogus"),
                json("{\"schema\":1,\"id\":\"bogus\",\"type\":\"action_rule\",\"rules\":{}}"));
        listener.apply(raw(
                Map.of(ResourceLocation.fromNamespaceAndPath("runic_gods", "aurex"), json(GOOD_GOD)),
                withBogus, Map.of(), Map.of()), null, null);

        assertEquals(before.generation(), RunicGodsDataManager.getSnapshot().generation());
    }

    @Test
    void aCleanReloadCommitsEveryDatasetAndBumpsTheGeneration() {
        RunicGodsReloadListener listener = listener(true);
        long before = RunicGodsDataManager.getSnapshot().generation();

        listener.apply(raw(
                Map.of(ResourceLocation.fromNamespaceAndPath("runic_gods", "aurex"), json(GOOD_GOD)),
                Map.of(ResourceLocation.fromNamespaceAndPath("runic_gods", "nature_offering"),
                        json("{\"schema\":1,\"id\":\"nature_offering\",\"type\":\"item_rule\",\"rules\":{}}")),
                Map.of(), Map.of()), null, null);

        DataSnapshot after = RunicGodsDataManager.getSnapshot();
        assertTrue(after.generation() > before);
        assertEquals(1, after.gods().size());
        assertEquals(1, after.offeringValidators().size());
    }

    private static RunicGodsReloadListener listener(boolean strict) {
        Predicate<ResourceLocation> noSpellProvider = null;
        return new RunicGodsReloadListener(GSON,
                () -> new GodDefinitionValidator(ITEMS::contains, MODS::contains, noSpellProvider,
                        ARCHETYPES, PROFILES, ACTIONS::contains),
                () -> strict);
    }

    @Test
    void malformedDefinitionInAnyDirectoryAbortsStrictReload() {
        RunicGodsReloadListener listener = listener(true);
        var goodGods = Map.of(ResourceLocation.fromNamespaceAndPath("runic_gods", "aurex"), json(GOOD_GOD));
        listener.apply(raw(goodGods, validators(), Map.of(), Map.of()), null, null);
        DataSnapshot before = RunicGodsDataManager.getSnapshot();
        var broken = Map.of(ResourceLocation.fromNamespaceAndPath("runic_gods", "broken"), json("[]"));
        Map<ResourceLocation, JsonElement> brokenValidators = new java.util.HashMap<>(validators());
        brokenValidators.putAll(broken);
        for (var invalid : java.util.List.of(
                raw(broken, validators(), Map.of(), Map.of()),
                raw(goodGods, brokenValidators, Map.of(), Map.of()),
                raw(goodGods, validators(), broken, Map.of()),
                raw(goodGods, validators(), Map.of(), broken),
                new RunicGodsReloadListener.RawData(goodGods, validators(), Map.of(), Map.of(), 1))) {
            listener.apply(invalid, null, null);
            assertSame(before, RunicGodsDataManager.getSnapshot());
        }
    }

    @Test
    void degradedModeCannotPublishAWorldThatDisconnectsClientsDuringSync() {
        RunicGodsReloadListener listener = listener(false);
        var id = ResourceLocation.fromNamespaceAndPath("runic_gods", "aurex");
        listener.apply(raw(Map.of(id, json(GOOD_GOD)), validators(), Map.of(), Map.of()), null, null);
        DataSnapshot before = RunicGodsDataManager.getSnapshot();
        var tooLong = json(GOOD_GOD).getAsJsonObject();
        tooLong.addProperty("display_name", "a".repeat(129));
        listener.apply(raw(Map.of(id, tooLong), validators(), Map.of(), Map.of()), null, null);
        assertSame(before, RunicGodsDataManager.getSnapshot());

        Map<ResourceLocation, JsonElement> oversized = new java.util.HashMap<>();
        for (int i = 0; i < 513; i++) {
            oversized.put(ResourceLocation.fromNamespaceAndPath("runic_gods", "aurex_" + i), json(god("aurex_" + i)));
        }
        listener.apply(raw(oversized, validators(), Map.of(), Map.of()), null, null);
        assertSame(before, RunicGodsDataManager.getSnapshot());
    }

    @Test
    void emptyParserResultCountsAsFailure() {
        var result = RunicGodsJsonLoader.parseAll("test",
                Map.of(ResourceLocation.fromNamespaceAndPath("runic_gods", "broken"), json("{}")),
                (id, object) -> java.util.Optional.empty());
        assertEquals(1, result.errors());
    }

    /** The one validator the fixture god names, so a clean god really is clean. */
    private static Map<ResourceLocation, JsonElement> validators() {
        return Map.of(ResourceLocation.fromNamespaceAndPath("runic_gods", "nature_offering"),
                json("{\"schema\":1,\"id\":\"nature_offering\",\"type\":\"item_rule\",\"rules\":{}}"));
    }

    @Test
    void aGodNamingNoLoadedValidatorIsRefusedInStrictMode() {
        RunicGodsReloadListener listener = listener(true);
        listener.apply(raw(Map.of(ResourceLocation.fromNamespaceAndPath("runic_gods", "aurex"), json(GOOD_GOD)),
                validators(), Map.of(), Map.of()), null, null);
        DataSnapshot before = RunicGodsDataManager.getSnapshot();

        listener.apply(raw(Map.of(ResourceLocation.fromNamespaceAndPath("runic_gods", "aurex"), json(GOOD_GOD)),
                Map.of(), Map.of(), Map.of()), null, null);

        assertSame(before, RunicGodsDataManager.getSnapshot(),
                "a god whose offering validator is missing must not replace a working snapshot");
    }

    private static RunicGodsReloadListener.RawData raw(Map<ResourceLocation, JsonElement> gods,
                                                       Map<ResourceLocation, JsonElement> validators,
                                                       Map<ResourceLocation, JsonElement> monuments,
                                                       Map<ResourceLocation, JsonElement> effects) {
        return new RunicGodsReloadListener.RawData(gods, validators, monuments, effects);
    }

    private static JsonElement json(String raw) {
        return JsonParser.parseString(raw);
    }
}
