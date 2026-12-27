package com.otectus.runic_gods.data;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.otectus.runic_gods.effect.effects.ConditionalCombatEffect.Condition;
import com.otectus.runic_gods.effect.effects.TransgressionEffect.TransgressionType;
import com.otectus.runic_gods.util.SafeEnums;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * RG-008: viren.json declares condition "in_natural_biome", which had no enum
 * constant, so Condition.valueOf threw and any Viren follower reaching ASCENDANT
 * crashed the tick. Effect construction needs live registries, so this works at
 * the level the bug lived at — the JSON values the parsers turn into enums.
 */
class VirenAscendantParseTest {

    private static final Path GODS_DIR =
            Path.of("src/main/resources/data/runic_gods/runic_gods/gods");

    @Test
    void virenAscendantConditionResolvesToARealConstant() throws IOException {
        JsonObject viren = read("viren");
        List<String> conditions = collect(viren, "condition");
        assertTrue(conditions.contains("in_natural_biome"),
                "viren.json no longer declares the condition this test guards");

        for (String raw : conditions) {
            assertEquals(raw.toUpperCase(Locale.ROOT),
                    SafeEnums.parse(Condition.class, raw, Condition.LOW_HEALTH).name(),
                    "viren condition '" + raw + "' fell back instead of resolving");
        }
    }

    @Test
    void everyGodParsesAndEveryDeclaredEnumValueExists() throws IOException {
        int checked = 0;
        try (Stream<Path> files = Files.list(GODS_DIR)) {
            for (Path file : files.filter(p -> p.toString().endsWith(".json")).toList()) {
                String name = file.getFileName().toString().replace(".json", "");
                JsonObject json = read(name);

                assertTrue(GodDefinition.fromJson(ResourceLocation.fromNamespaceAndPath("runic_gods", name), json).isPresent(),
                        name + " failed to parse");

                // A value that falls back is exactly the RG-008 shape: the enum
                // constant the datapack names does not exist.
                for (String raw : collect(json, "condition")) {
                    assertEquals(raw.toUpperCase(Locale.ROOT),
                            SafeEnums.parse(Condition.class, raw, Condition.LOW_HEALTH).name(),
                            name + " declares unknown condition '" + raw + "'");
                }
                for (String raw : collect(json, "transgression_type")) {
                    assertEquals(raw.toUpperCase(Locale.ROOT),
                            SafeEnums.parse(TransgressionType.class, raw, TransgressionType.SHADOW_SIGHT).name(),
                            name + " declares unknown transgression_type '" + raw + "'");
                }
                checked++;
            }
        }
        assertEquals(8, checked, "expected the 8 built-in gods");
    }

    /** Every string value stored under {@code key}, anywhere in the tree. */
    private static List<String> collect(JsonElement element, String key) {
        List<String> out = new ArrayList<>();
        if (element.isJsonObject()) {
            JsonObject object = element.getAsJsonObject();
            for (var entry : object.entrySet()) {
                if (entry.getKey().equals(key) && entry.getValue().isJsonPrimitive()) {
                    out.add(entry.getValue().getAsString());
                } else {
                    out.addAll(collect(entry.getValue(), key));
                }
            }
        } else if (element.isJsonArray()) {
            for (JsonElement child : (JsonArray) element) {
                out.addAll(collect(child, key));
            }
        }
        return out;
    }

    private static JsonObject read(String name) throws IOException {
        try (Reader reader = Files.newBufferedReader(GODS_DIR.resolve(name + ".json"), StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        }
    }
}
