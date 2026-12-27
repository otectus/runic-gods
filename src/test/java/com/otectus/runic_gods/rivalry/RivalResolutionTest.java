package com.otectus.runic_gods.rivalry;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.otectus.runic_gods.data.GodDefinition;
import com.otectus.runic_gods.util.RunicIds;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Rival ids are authored bare ("umbriel"). ResourceLocation.tryParse would turn
 * that into minecraft:umbriel, which matches no god, and rival pressure would be
 * silently dead for every deity. This pins the resolution to the god's own
 * namespace and asserts the target actually exists.
 */
class RivalResolutionTest {

    private static final Path GODS_DIR =
            Path.of("src/main/resources/data/runic_gods/runic_gods/gods");

    @Test
    void everyRivalResolvesToAnExistingRunicGod() throws IOException {
        Map<ResourceLocation, GodDefinition> gods = loadGods();
        assertEquals(8, gods.size(), "expected the 8 built-in gods");

        for (Map.Entry<ResourceLocation, GodDefinition> entry : gods.entrySet()) {
            ResourceLocation godId = entry.getKey();
            GodDefinition.RivalDefinition rivals = entry.getValue().rivals();
            assertNotNull(rivals, godId + " declares no rivals block");

            assertRivalResolves(gods, godId, "primary", rivals.primary());
            assertRivalResolves(gods, godId, "secondary", rivals.secondary());
        }
    }

    private void assertRivalResolves(Map<ResourceLocation, GodDefinition> gods,
                                     ResourceLocation godId, String slot, String raw) {
        assertFalse(raw.isEmpty(), godId + " has an empty " + slot + " rival");

        ResourceLocation rivalId = RunicIds.tryResolve(raw, godId.getNamespace()).orElse(null);
        assertNotNull(rivalId, godId + " " + slot + " rival '" + raw + "' is malformed");
        assertEquals("runic_gods", rivalId.getNamespace(),
                godId + " " + slot + " rival resolved outside runic_gods");
        assertTrue(gods.containsKey(rivalId),
                godId + " " + slot + " rival " + rivalId + " is not a loaded god");
        assertNotEquals(godId, rivalId, godId + " is its own " + slot + " rival");
    }

    private static Map<ResourceLocation, GodDefinition> loadGods() throws IOException {
        Map<ResourceLocation, GodDefinition> gods = new LinkedHashMap<>();
        try (Stream<Path> files = Files.list(GODS_DIR)) {
            for (Path file : files.filter(p -> p.toString().endsWith(".json")).toList()) {
                String name = file.getFileName().toString().replace(".json", "");
                ResourceLocation id = ResourceLocation.fromNamespaceAndPath("runic_gods", name);
                try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                    JsonObject json = JsonParser.parseReader(reader).getAsJsonObject();
                    GodDefinition.fromJson(id, json).ifPresent(def -> gods.put(id, def));
                }
            }
        }
        return gods;
    }
}
