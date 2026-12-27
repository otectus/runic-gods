package com.otectus.runic_gods.data;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.otectus.runic_gods.TestBootstrap;
import com.otectus.runic_gods.capability.DivineTier;
import com.otectus.runic_gods.data.validation.ContentCompiler;
import com.otectus.runic_gods.data.validation.Diagnostic;
import com.otectus.runic_gods.data.validation.GodDefinitionValidator;
import com.otectus.runic_gods.item.ability.DivineAbilityRegistry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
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
import java.util.Set;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The documented custom-god example is a working datapack, not prose: Halvane
 * compiles next to the shipped pantheon under the same strict rules a reload
 * applies, with no error or warning, and gets everything a built-in god has.
 */
class CustomGodExampleTest {

    private static final Path EXAMPLE = Path.of("docs/examples/halvane-datapack/data/runic_example/runic_gods");
    private static final Path BUILT_IN = Path.of("src/main/resources/data/runic_gods/runic_gods");
    private static final ResourceLocation HALVANE = ResourceLocation.fromNamespaceAndPath("runic_example", "halvane");

    @BeforeAll
    static void bootstrap() {
        TestBootstrap.ensure();
        DivineAbilityRegistry.init();
    }

    @Test
    void theExampleGodPassesTheLoadTimeValidator() throws IOException {
        JsonObject json = read(EXAMPLE.resolve("gods"), "runic_example").get(HALVANE);
        assertNotNull(json, "example god file not found under " + EXAMPLE.toAbsolutePath());
        GodDefinition god = GodDefinition.fromJson(HALVANE, json).orElseThrow();

        GodDefinitionValidator validator = new GodDefinitionValidator(
                BuiltInRegistries.ITEM::containsKey,
                Set.of("minecraft", "runic_gods")::contains,
                null,
                Set.of(ResourceLocation.fromNamespaceAndPath("runic_gods", "melee")),
                Set.of(ResourceLocation.fromNamespaceAndPath("runic_gods", "life")),
                id -> Set.of(ResourceLocation.fromNamespaceAndPath("runic_gods", "life/heal"),
                        ResourceLocation.fromNamespaceAndPath("runic_gods", "life/roots")).contains(id));
        List<String> problems = validator.validate(HALVANE, god).stream().map(Diagnostic::format).toList();
        assertTrue(problems.isEmpty(), "the example raised diagnostics:\n" + String.join("\n", problems));

        // A datapack god with no resource pack still names a rig that exists.
        assertEquals(ResourceLocation.fromNamespaceAndPath("runic_gods", "geo/god_boss.geo.json"), god.modelResource());
    }

    @Test
    void theExampleCompilesBesideThePantheonWithEverythingABuiltInGodHas() throws IOException {
        Map<ResourceLocation, GodDefinition> gods = new HashMap<>();
        Map<ResourceLocation, JsonObject> godFiles = new HashMap<>(read(BUILT_IN.resolve("gods"), "runic_gods"));
        godFiles.putAll(read(EXAMPLE.resolve("gods"), "runic_example"));
        godFiles.forEach((id, json) -> gods.put(id, GodDefinition.fromJson(id, json).orElseThrow()));

        Map<ResourceLocation, OfferingValidatorDefinition> validators = new HashMap<>();
        Map<ResourceLocation, JsonObject> validatorFiles =
                new HashMap<>(read(BUILT_IN.resolve("offering_validators"), "runic_gods"));
        validatorFiles.putAll(read(EXAMPLE.resolve("offering_validators"), "runic_example"));
        validatorFiles.forEach((id, json) ->
                validators.put(id, OfferingValidatorDefinition.fromJson(id, json).orElseThrow()));

        Map<ResourceLocation, JsonElement> devotion = new HashMap<>(read(BUILT_IN.resolve("devotion"), "runic_gods"));
        devotion.putAll(read(EXAMPLE.resolve("devotion"), "runic_example"));

        ContentCompiler.Result result = new ContentCompiler(BuiltInContentCompilesTest.vanillaLookups())
                .compile(gods, validators, devotion);

        List<String> problems = new ArrayList<>();
        for (Diagnostic diagnostic : result.diagnostics()) {
            if (diagnostic.isError() || HALVANE.equals(diagnostic.godId())) problems.add(diagnostic.format());
        }
        assertTrue(problems.isEmpty(), "compiling with the example raised:\n" + String.join("\n", problems));
        assertEquals(9, result.gods().size(), "the example must join the eight built-in gods");

        CompiledGod halvane = result.gods().get(HALVANE);
        assertNotNull(halvane, "the example god did not compile");
        for (DivineTier tier : DivineTier.values()) {
            if (tier.getLevel() == 0) continue;
            assertFalse(halvane.blessings().effectiveFor(tier).isEmpty(), "Halvane grants nothing at " + tier);
            assertTrue(halvane.rituals().containsKey(tier), "Halvane has no ritual at " + tier);
        }
        assertEquals(3, halvane.devotion().objectives().size());
        assertNotNull(halvane.devotion().vow(), "the example declares a vow");
        assertNotNull(halvane.devotion().feat(), "the example declares an Ascendant feat");
    }

    private static Map<ResourceLocation, JsonObject> read(Path dir, String namespace) throws IOException {
        Map<ResourceLocation, JsonObject> out = new HashMap<>();
        try (Stream<Path> files = Files.list(dir)) {
            for (Path file : files.filter(p -> p.toString().endsWith(".json")).toList()) {
                String name = file.getFileName().toString().replace(".json", "");
                try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                    out.put(ResourceLocation.fromNamespaceAndPath(namespace, name), JsonParser.parseReader(reader).getAsJsonObject());
                }
            }
        }
        return out;
    }
}
