package com.otectus.runic_gods.offering;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.otectus.runic_gods.data.OfferingValidatorDefinition;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * RG-013/014: an unresolved validator used to fall back to AlwaysValidValidator,
 * turning a datapack typo into unlimited favor. Offerings must fail closed, and
 * no shipped validator may name a type this build does not implement.
 */
class ValidatorFailClosedTest {

    private static final Path VALIDATORS_DIR =
            Path.of("src/main/resources/data/runic_gods/runic_gods/offering_validators");

    @Test
    void unknownGodIdYieldsADenyingValidator() {
        OfferingValidator validator = OfferingValidatorRegistry.getValidator("no_such_validator_" + System.nanoTime());
        assertEquals("deny_all", validator.getValidatorId());
    }

    @Test
    void nullAndEmptyIdsDeny() {
        assertEquals("deny_all", OfferingValidatorRegistry.getValidator(null).getValidatorId());
        assertEquals("deny_all", OfferingValidatorRegistry.getValidator("").getValidatorId());
    }

    @Test
    void unknownTypeIsALoadTimeErrorNotAPermissiveFallback() throws IOException {
        JsonObject json = JsonParser.parseString(
                "{\"schema\":1,\"id\":\"bogus\",\"type\":\"action_rule\",\"rules\":{}}").getAsJsonObject();
        OfferingValidatorDefinition def = OfferingValidatorDefinition
                .fromJson(ResourceLocation.fromNamespaceAndPath("runic_gods", "bogus"), json).orElseThrow();

        assertFalse(OfferingValidatorRegistry.isSupportedType(def));
        assertThrows(IllegalArgumentException.class,
                () -> OfferingValidatorRegistry.createValidator("bogus", def));
    }

    @Test
    void everyBuiltInValidatorNamesAnImplementedType() throws IOException {
        int checked = 0;
        try (Stream<Path> files = Files.list(VALIDATORS_DIR)) {
            for (Path file : files.filter(p -> p.toString().endsWith(".json")).toList()) {
                String name = file.getFileName().toString().replace(".json", "");
                ResourceLocation id = ResourceLocation.fromNamespaceAndPath("runic_gods", name);
                try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                    JsonObject json = JsonParser.parseReader(reader).getAsJsonObject();
                    OfferingValidatorDefinition def =
                            OfferingValidatorDefinition.fromJson(id, json).orElseThrow();
                    // Construction needs live item registries, so this checks the
                    // declared type — which is what silently resolved to the
                    // permissive fallback before.
                    assertTrue(OfferingValidatorRegistry.isSupportedType(def),
                            name + " names an unimplemented validator type");
                    checked++;
                }
            }
        }
        assertTrue(checked > 0, "no built-in validators were checked");
    }
}
