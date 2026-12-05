package com.otectus.runic_gods.data;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The built-in gods' Iron's Spells entries, against Iron's Spells 3.16.4 (the
 * Runecraft RPG build). The loader only warns about these, at runtime and only
 * with the mod installed; this keeps them from coming back unnoticed.
 */
class BuiltInSpellPoolsTest {

    private static final Path GODS_DIR = Path.of("src/main/resources/data/runic_gods/runic_gods/gods");

    /** Ids the 0.3.0 pools used that 3.16.4 does not register. */
    private static final Set<String> UNREGISTERED = Set.of("frost_storm", "arcane_blast", "darkness", "soul_reaper");

    /**
     * Every 3.16.4 spell whose cast type is CONTINUOUS. An avatar casts at once,
     * so these always fall back (IronsSpellsCompat.isChanneled).
     */
    private static final Set<String> CHANNELED = Set.of("blaze_storm", "cloud_of_regeneration", "cone_of_cold",
            "dragon_breath", "electrocute", "fire_breath", "poison_breath", "ray_of_siphoning", "starfall", "telekinesis");

    @Test
    void everyBuiltInSpellIsRegisteredAndCastable() throws IOException {
        List<String> ids = new ArrayList<>();
        try (Stream<Path> files = Files.list(GODS_DIR)) {
            for (Path file : files.filter(p -> p.toString().endsWith(".json")).toList()) {
                var boss = JsonParser.parseString(Files.readString(file)).getAsJsonObject().getAsJsonObject("boss");
                for (JsonElement entry : boss.getAsJsonArray("spell_pool")) {
                    String id = entry.getAsJsonObject().get("spell_id").getAsString();
                    ids.add(file.getFileName() + " " + id);
                    assertTrue(id.startsWith("irons_spellbooks:"), file + ": " + id);
                    String path = id.substring(id.indexOf(':') + 1);
                    assertFalse(UNREGISTERED.contains(path), file + " names unregistered spell " + id);
                    assertFalse(CHANNELED.contains(path), file + " names channeled spell " + id
                            + ", which an avatar can only replace with its fallback");
                }
            }
        }
        assertTrue(ids.size() >= 80, "expected the eight built-in pools, read " + ids.size() + " entries");
    }
}
