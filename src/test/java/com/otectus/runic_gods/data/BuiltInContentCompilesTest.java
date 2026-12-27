package com.otectus.runic_gods.data;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.otectus.runic_gods.TestBootstrap;
import com.otectus.runic_gods.capability.DivineTier;
import com.otectus.runic_gods.data.validation.ContentCompiler;
import com.otectus.runic_gods.data.validation.Diagnostic;
import com.otectus.runic_gods.effect.BlessingCompiler;
import com.otectus.runic_gods.item.ability.DivineAbilityRegistry;
import com.otectus.runic_gods.monument.MonumentAbilityExecutor;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.ai.attributes.Attribute;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Every shipped god and offering validator compiles under the same strict rules
 * a datapack reload applies, against the real vanilla registries: every tier of
 * every god, including the ones a short smoke test never reaches.
 */
class BuiltInContentCompilesTest {

    private static final Path GODS = Path.of("src/main/resources/data/runic_gods/runic_gods/gods");
    private static final Path VALIDATORS = Path.of("src/main/resources/data/runic_gods/runic_gods/offering_validators");
    private static final Path DEVOTION = Path.of("src/main/resources/data/runic_gods/runic_gods/devotion");

    @BeforeAll
    static void bootstrap() {
        TestBootstrap.ensure();
        DivineAbilityRegistry.init();
    }

    static ContentCompiler.Lookups vanillaLookups() {
        BlessingCompiler.Registries registries = new BlessingCompiler.Registries() {
            @Override
            public Attribute attribute(ResourceLocation id) {
                return BuiltInRegistries.ATTRIBUTE.containsKey(id) ? BuiltInRegistries.ATTRIBUTE.get(id) : null;
            }

            @Override
            public MobEffect effect(ResourceLocation id) {
                return BuiltInRegistries.MOB_EFFECT.containsKey(id) ? BuiltInRegistries.MOB_EFFECT.get(id) : null;
            }
        };
        return new ContentCompiler.Lookups() {
            @Override
            public BlessingCompiler.Registries registries() {
                return registries;
            }

            @Override
            public boolean entityType(ResourceLocation id) {
                return BuiltInRegistries.ENTITY_TYPE.containsKey(id);
            }

            @Override
            public boolean ritualType(String type) {
                return MonumentAbilityExecutor.knownTypes().contains(type);
            }

            @Override
            public boolean weaponAbilityType(String type) {
                return DivineAbilityRegistry.has(type);
            }

            @Override
            public boolean item(ResourceLocation id) {
                return BuiltInRegistries.ITEM.containsKey(id);
            }
        };
    }

    static ContentCompiler.Result compileBuiltIns() throws IOException {
        Map<ResourceLocation, GodDefinition> gods = new HashMap<>();
        for (Map.Entry<ResourceLocation, JsonObject> entry : read(GODS).entrySet()) {
            gods.put(entry.getKey(), GodDefinition.fromJson(entry.getKey(), entry.getValue()).orElseThrow());
        }
        Map<ResourceLocation, OfferingValidatorDefinition> validators = new HashMap<>();
        for (Map.Entry<ResourceLocation, JsonObject> entry : read(VALIDATORS).entrySet()) {
            validators.put(entry.getKey(),
                    OfferingValidatorDefinition.fromJson(entry.getKey(), entry.getValue()).orElseThrow());
        }
        Map<ResourceLocation, com.google.gson.JsonElement> devotion = new HashMap<>(read(DEVOTION));
        return new ContentCompiler(vanillaLookups()).compile(gods, validators, devotion);
    }

    @Test
    void everyShippedGodAndValidatorCompilesWithoutErrors() throws IOException {
        ContentCompiler.Result result = compileBuiltIns();
        List<String> errors = new ArrayList<>();
        for (Diagnostic diagnostic : result.diagnostics()) {
            if (diagnostic.isError()) errors.add(diagnostic.format());
        }
        assertTrue(errors.isEmpty(), "shipped content failed strict compilation:\n" + String.join("\n", errors));
        assertEquals(8, result.gods().size(), "every built-in god must compile");
    }

    @Test
    void everyTierOfEveryGodGrantsSomething() throws IOException {
        ContentCompiler.Result result = compileBuiltIns();
        for (CompiledGod god : result.gods().values()) {
            for (DivineTier tier : DivineTier.values()) {
                if (tier.getLevel() == 0) continue;
                assertFalse(god.blessings().effectiveFor(tier).isEmpty(), god.id() + " grants nothing at " + tier);
                assertTrue(god.rituals().containsKey(tier), god.id() + " has no ritual at " + tier);
            }
        }
    }

    @Test
    void everyGodHasThreeObjectivesAVowAndAFeat() throws IOException {
        ContentCompiler.Result result = compileBuiltIns();
        int objectives = 0;
        for (CompiledGod god : result.gods().values()) {
            var devotion = god.devotion();
            assertEquals(3, devotion.objectives().size(), god.id() + " must declare three devotion objectives");
            assertTrue(devotion.vow() != null, god.id() + " has no vow");
            assertTrue(devotion.feat() != null, god.id() + " has no Ascendant feat");
            boolean peaceful = devotion.feat().anyOf().stream().anyMatch(alt -> !alt.avatar());
            boolean combat = devotion.feat().anyOf().stream().anyMatch(alt -> alt.avatar());
            assertTrue(peaceful && combat, god.id() + " needs both a peaceful and a combat road to Ascendant");
            objectives += devotion.objectives().size();
        }
        assertEquals(24, objectives);
    }

    @Test
    void noShippedEntryReliesOnALegacyAlias() throws IOException {
        // The aliases exist for third-party packs; shipped data uses the canonical keys.
        ContentCompiler.Result result = compileBuiltIns();
        List<String> warnings = result.diagnostics().stream()
                .filter(d -> !d.isError())
                .map(Diagnostic::format)
                .toList();
        assertTrue(warnings.isEmpty(), "shipped content raised warnings:\n" + String.join("\n", warnings));
    }

    private static Map<ResourceLocation, JsonObject> read(Path dir) throws IOException {
        Map<ResourceLocation, JsonObject> out = new HashMap<>();
        try (Stream<Path> files = Files.list(dir)) {
            for (Path file : files.filter(p -> p.toString().endsWith(".json")).toList()) {
                String name = file.getFileName().toString().replace(".json", "");
                try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                    out.put(ResourceLocation.fromNamespaceAndPath("runic_gods", name), JsonParser.parseReader(reader).getAsJsonObject());
                }
            }
        }
        return out;
    }
}
