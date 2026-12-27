package com.otectus.runic_gods.data;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.otectus.runic_gods.data.validation.Diagnostic;
import com.otectus.runic_gods.data.validation.GodDefinitionValidator;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Guards acceptance criterion 4: every shipped god must validate clean against the
 * ids the mod actually registers, so a renamed item or a mistyped profile fails in
 * CI rather than at data-load time in someone's world.
 */
class BuiltInDefinitionsValidateTest {

    private static final Path GODS_DIR =
            Path.of("src/main/resources/data/runic_gods/runic_gods/gods");
    private static final Path MOD_ITEMS =
            Path.of("src/main/java/com/otectus/runic_gods/registry/ModItems.java");

    /** Pulls every {@code ITEMS.register("<id>"} from the item registry class. */
    private static final Pattern REGISTERED_ITEM = Pattern.compile("ITEMS\\.register\\(\"([^\"]+)\"");

    /** Vanilla fallback weapons named by the shipped definitions. */
    private static final Set<String> VANILLA_ITEMS = Set.of(
            "iron_sword", "golden_sword", "diamond_sword", "netherite_sword", "diamond_hoe", "bow"
    );

    private static final Set<ResourceLocation> ARCHETYPES = Set.of(
            ResourceLocation.fromNamespaceAndPath("runic_gods", "melee"),
            ResourceLocation.fromNamespaceAndPath("runic_gods", "ranged_bow"),
            ResourceLocation.fromNamespaceAndPath("runic_gods", "ranged_crossbow"),
            ResourceLocation.fromNamespaceAndPath("runic_gods", "caster")
    );

    /** The action names each domain profile registers, mirrored from the profile classes. */
    private static final Map<String, Set<String>> DOMAIN_ACTIONS = Map.of(
            "creation", Set.of("shockwave", "knockup"),
            "time", Set.of("slow_bolt", "slow_zone"),
            "war", Set.of("strength_burst", "shockwave"),
            "order", Set.of("suppression_zone", "decree_bolt"),
            "death", Set.of("drain_bolt", "wither_pulse"),
            "arcana", Set.of("magic_bolt", "displace"),
            "chaos", Set.of("random_bolt", "blink"),
            "life", Set.of("roots", "heal", "summon")
    );

    @Test
    void everyShippedGodValidatesWithoutErrors() {
        Map<ResourceLocation, GodDefinition> gods = loadGods();
        assertEquals(DOMAIN_ACTIONS.size(), gods.size(),
                "expected one built-in god per domain, found: " + gods.size());

        GodDefinitionValidator validator = new GodDefinitionValidator(
                items()::contains,
                Set.of("minecraft", "runic_gods")::contains,
                (Predicate<ResourceLocation>) null,
                ARCHETYPES,
                profiles(),
                actions()::contains
        );

        List<String> errors = new ArrayList<>();
        for (Map.Entry<ResourceLocation, GodDefinition> entry : gods.entrySet()) {
            for (Diagnostic diagnostic : validator.validate(entry.getKey(), entry.getValue())) {
                if (diagnostic.isError()) errors.add(diagnostic.format());
            }
        }
        assertTrue(errors.isEmpty(), "shipped definitions produced errors:\n" + String.join("\n", errors));
    }

    // --- Fixtures ---

    /** Item ids the mod registers, plus the vanilla ids the definitions fall back to. */
    private static Set<ResourceLocation> items() {
        Assumptions.assumeTrue(Files.isRegularFile(MOD_ITEMS),
                "item registry not found at " + MOD_ITEMS.toAbsolutePath());

        Set<ResourceLocation> ids = new HashSet<>();
        try {
            Matcher matcher = REGISTERED_ITEM.matcher(Files.readString(MOD_ITEMS, StandardCharsets.UTF_8));
            while (matcher.find()) {
                ids.add(ResourceLocation.fromNamespaceAndPath("runic_gods", matcher.group(1)));
            }
        } catch (IOException e) {
            fail("could not read " + MOD_ITEMS + ": " + e.getMessage());
        }
        assertFalse(ids.isEmpty(), "no registered items found in " + MOD_ITEMS);

        VANILLA_ITEMS.forEach(path -> ids.add(ResourceLocation.fromNamespaceAndPath("minecraft", path)));
        return ids;
    }

    private static Set<ResourceLocation> profiles() {
        Set<ResourceLocation> ids = new HashSet<>();
        ids.add(ResourceLocation.fromNamespaceAndPath("runic_gods", "default"));
        DOMAIN_ACTIONS.keySet().forEach(domain -> ids.add(ResourceLocation.fromNamespaceAndPath("runic_gods", domain)));
        return ids;
    }

    private static Set<ResourceLocation> actions() {
        Set<ResourceLocation> ids = new HashSet<>();
        DOMAIN_ACTIONS.forEach((domain, names) ->
                names.forEach(name -> ids.add(ResourceLocation.fromNamespaceAndPath("runic_gods", domain + "/" + name))));
        return ids;
    }

    /** Parses the shipped god JSONs, or skips the test when they are not on disk. */
    private static Map<ResourceLocation, GodDefinition> loadGods() {
        Assumptions.assumeTrue(Files.isDirectory(GODS_DIR),
                "god definitions not found at " + GODS_DIR.toAbsolutePath());

        Map<ResourceLocation, GodDefinition> gods = new LinkedHashMap<>();
        try (Stream<Path> files = Files.list(GODS_DIR)) {
            for (Path file : files.filter(p -> p.toString().endsWith(".json")).toList()) {
                String name = file.getFileName().toString().replace(".json", "");
                ResourceLocation location = ResourceLocation.fromNamespaceAndPath("runic_gods", name);
                try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                    JsonObject json = JsonParser.parseReader(reader).getAsJsonObject();
                    Optional<GodDefinition> parsed = GodDefinition.fromJson(location, json);
                    assertTrue(parsed.isPresent(), name + " failed to parse");
                    gods.put(location, parsed.get());
                }
            }
        } catch (IOException e) {
            fail("could not read god definitions: " + e.getMessage());
        }
        return gods;
    }
}
