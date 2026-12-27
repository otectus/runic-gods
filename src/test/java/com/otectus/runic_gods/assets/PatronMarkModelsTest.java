package com.otectus.runic_gods.assets;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.otectus.runic_gods.util.PatronMarks;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Every bound rune, sigil and token resolves to its patron's mark: the item models'
 * overrides list the marks in {@link PatronMarks} order at the values its predicate
 * returns, and every mark and base texture exists.
 */
class PatronMarkModelsTest {

    private static final Path ASSETS = Path.of("src/main/resources/assets/runic_gods");

    @Test
    void overridesFollowThePredicateForEveryRole() throws IOException {
        List<String> marks = new ArrayList<>(PatronMarks.BUILT_IN);
        marks.add(PatronMarks.OTHER);
        for (String role : List.of("rune", "deity_sigil", "challenge_token")) {
            JsonObject model = read(ASSETS.resolve("models/item/" + role + ".json"));
            JsonArray overrides = model.getAsJsonArray("overrides");
            assertEquals(marks.size(), overrides.size(), role);
            for (int i = 0; i < marks.size(); i++) {
                JsonObject override = overrides.get(i).getAsJsonObject();
                ResourceLocation god = marks.get(i).equals(PatronMarks.OTHER) ? ResourceLocation.fromNamespaceAndPath("my_pack", "sol")
                        : ResourceLocation.fromNamespaceAndPath("runic_gods", marks.get(i));
                assertEquals(PatronMarks.predicate(god), override.getAsJsonObject("predicate").get("runic_gods:patron").getAsFloat(),
                        role + " " + marks.get(i));
                assertEquals(marks.get(i), PatronMarks.mark(god));
                String target = override.get("model").getAsString();
                assertEquals("runic_gods:item/" + role + "_patron_" + marks.get(i), target);
                JsonObject bound = read(ASSETS.resolve("models/item/" + target.substring("runic_gods:item/".length()) + ".json"));
                for (var texture : bound.getAsJsonObject("textures").entrySet()) {
                    String path = texture.getValue().getAsString().substring("runic_gods:".length());
                    assertTrue(Files.isRegularFile(ASSETS.resolve("textures/" + path + ".png")), path);
                }
                assertEquals("runic_gods:item/patron/" + marks.get(i), bound.getAsJsonObject("textures").get("layer1").getAsString());
            }
        }
    }

    @Test
    void unboundItemsKeepTheirPlainMark() {
        assertEquals(0f, PatronMarks.predicate(null));
        assertNull(PatronMarks.mark(null));
        // A god with a built-in name in another namespace is not that god.
        assertEquals(PatronMarks.OTHER, PatronMarks.mark(ResourceLocation.fromNamespaceAndPath("my_pack", "aurex")));
    }

    private static JsonObject read(Path path) throws IOException {
        return JsonParser.parseString(Files.readString(path)).getAsJsonObject();
    }
}
